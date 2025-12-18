package com.redhat.sso.ninja.controllers;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonGenerationException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.google.common.base.Joiner;
import com.redhat.sso.ninja.Config;
import com.redhat.sso.ninja.Database2;
import com.redhat.sso.ninja.Database2.EVENT_FIELDS;
import com.redhat.sso.ninja.ExportController;
import com.redhat.sso.ninja.utils.MapBuilder;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api")
@jakarta.enterprise.context.ApplicationScoped
public class EventsController {
    private static final Logger log = Logger.getLogger(EventsController.class);
    
    @Inject
    Database2 database;
    
    @Inject
    Config config;
    
    private Map<String, String> buildFilters(String user, String events, String daysOld, String asCSV, String manager, String eol) {
        return new MapBuilder<String, String>(true)
                .put("user", user)
                .put("events", events)
                .put("daysOld", daysOld)
                .put("asCSV", asCSV)
                .put("manager", manager)
                .put("eol", eol)
                .build();
    }
    
    @GET
    @Path("/v2/events/export/{format}")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response getEventsV2Export(@QueryParam("user") String user, 
                                      @QueryParam("events") String events,
                                      @QueryParam("daysOld") String daysOld,
                                      @QueryParam("manager") String manager,
                                      @QueryParam("eol") String eol,
                                      @PathParam("format") String format) throws JsonGenerationException, JsonMappingException, IOException {
        Map<String, String> filters = buildFilters(user, events, daysOld, null, manager, eol);
        List<Map<String, String>> data = getFilteredEvents2(filters);
        
        Set<String> headerset = new HashSet<>();
        for (Map<String, String> row : data)
            headerset.addAll(row.keySet());
        List<String> headers = new ArrayList<>();
        headers.addAll(headerset);
        
        // Sort the data columns
        headers.sort(new ExportController.HeaderComparator(new String[]{"timestamp", "type", "text", "user"}));
        
        Map<String, String> dataHeaderMapping = new MapBuilder<String, String>().build();
        
        // export the data
        ExportController exportController = new ExportController();
        return exportController.writeExportFile("Events", format, headers, data, dataHeaderMapping);
    }
    
    // Admin/Support UI call to display all events, user events or specific types of events
    @GET
    @Path("/v2/events")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getEventsV2(@QueryParam("user") String user,
                                 @QueryParam("events") String events,
                                 @QueryParam("daysOld") String daysOld,
                                 @QueryParam("asCSV") String asCSV,
                                 @QueryParam("manager") String manager,
                                 @QueryParam("eol") String eol) throws JsonGenerationException, JsonMappingException, IOException {
        Map<String, String> filters = buildFilters(user, events, daysOld, asCSV, manager, eol);
        return Response.status(200)
                .header("Access-Control-Allow-Origin", "*")
                .header("Cache-Control", "no-store, must-revalidate, no-cache, max-age=0")
                .header("Pragma", "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .entity(getFilteredEvents2(filters))
                .build();
    }
    
    public String getEventsV2(Map<String, String> filters) throws JsonGenerationException, JsonMappingException, IOException {
        boolean asCSV = "true".equalsIgnoreCase(filters.get("asCSV"));
        return asCSV ? jsonToCSV(getFilteredEvents2(filters), filters)
                : new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(getFilteredEvents2(filters));
    }
    
    public String jsonToCSV(List<Map<String, String>> events, Map<String, String> filters) throws JsonGenerationException, JsonMappingException, IOException {
        // go through the events in the time window and extract/build the points values
        Map<String, Map<String, String>> userMap = database.getUsers();
        String eol = filters.get("eol");
        
        Pattern regex1 = Pattern.compile("(\\d+) point.* added to (.+) \\((.+)\\)");
        Pattern regex2 = Pattern.compile("(\\d+) point.* added to (.+)");
        
        List<String> result = new ArrayList<>();
        result.add("Timestamp,User,Email,Manager,Type,Points,Pool,Source");
        for (Map<String, String> event : events) {
            String ts = event.get(EVENT_FIELDS.TIMESTAMP.v);
            String user = event.get(EVENT_FIELDS.USER.v);
            String email = userMap.containsKey(user) ? userMap.get(user).get("email") : "unknown";
            String manager = event.containsKey("user.manager") ? event.get("user.manager") : "";
            String type = event.get(EVENT_FIELDS.TYPE.v);
            String text = event.get(EVENT_FIELDS.TEXT.v);
            String points = event.get(EVENT_FIELDS.POINTS.v);
            String pool = event.get(EVENT_FIELDS.POOL.v);
            String source = event.get(EVENT_FIELDS.SOURCE.v);
            
            if (null != source && !"".equals(source)) {
                result.add(Joiner.on(",").join(ts, user, email, manager, type, points, pool, source));
            } else {
                Matcher m1 = regex1.matcher(text);
                Matcher m2 = regex2.matcher(text);
                if (m1.find()) {
                    points = m1.group(1);
                    pool = m1.group(2);
                    source = m1.group(3);
                    result.add(Joiner.on(",").join(ts, user, type, points, pool, source));
                } else if (m2.find()) {
                    points = m2.group(1);
                    pool = m2.group(2);
                    result.add(Joiner.on(",").join(ts, user, type, points, pool, ""));
                } else {
                    result.add(Joiner.on(",").join(null != ts ? ts : "null", null != user ? user : "null",
                            null != type ? type : "null", "", "", null != text ? text : "null"));
                }
            }
        }
        
        if (StringUtils.isBlank(eol) || "CRLF".equals(eol))
            eol = "\n";
        
        String r = "";
        for (String l : result) {
            r += l + eol;
        }
        
        return r;
    }
    
    public List<Map<String, String>> getAllEvents() throws JsonGenerationException, JsonMappingException, IOException {
        return getFilteredEvents2(new MapBuilder<String, String>().build());
    }
    
    private List<Map<String, String>> getFilteredEvents2(Map<String, String> filters)
            throws JsonGenerationException, JsonMappingException, IOException {
        List<Map<String, String>> result = new ArrayList<>();
        
        if (filters.size() <= 0) {
            result = new ArrayList<>(database.getEvents());
        } else {
            Date filterDate = null;
            if (filters.containsKey("daysOld")) {
                Calendar cal = Calendar.getInstance();
                cal.add(Calendar.DAY_OF_MONTH, -1 * Integer.parseInt(filters.get("daysOld")));
                filterDate = cal.getTime();
            }
            
            for (Map<String, String> e : database.getEvents()) {
                boolean include = !filters.containsKey("daysOld");
                try {
                    Date date = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm").parse(e.get(EVENT_FIELDS.TIMESTAMP.v));
                    if (null != filterDate && date.after(filterDate))
                        include = true;
                } catch (ParseException e1) {
                    log.warn("Failed to parse date", e1);
                }
                
                if (include) {
                    if (filters.containsKey("user") && !e.get(EVENT_FIELDS.USER.v).matches(filters.get("user")))
                        include = false;
                    
                    // include if it contains ANY events listed in the filter
                    if (include && filters.containsKey("events")) {
                        String[] eventsSplit = filters.get("events").split(",");
                        boolean matchesAtLeastOne = false;
                        for (String event : eventsSplit) {
                            matchesAtLeastOne = matchesAtLeastOne || e.get(EVENT_FIELDS.TYPE.v).matches(event);
                        }
                        if (!matchesAtLeastOne) {
                            include = false;
                        }
                    }
                    
                    if (include)
                        result.add(new HashMap<>(e));
                }
            }
        }
        
        // TODO: Manager filtering would require LDAP integration
        // For now, we skip the manager filtering logic
        
        // Enrich the event results without affecting the stored data
        for (Map<String, String> v : result) {
            // add a generated "text" field if none exists
            if ("Points Increment".equals(v.get(EVENT_FIELDS.TYPE.v)) && !v.containsKey(EVENT_FIELDS.TEXT.v)) {
                Integer points = Integer.parseInt(v.get(EVENT_FIELDS.POINTS.v));
                v.put(EVENT_FIELDS.TEXT.v,
                        points + " point" + (points <= 1 ? "" : "s") + " added to " + v.get(EVENT_FIELDS.POOL.v) + " "
                                + v.get(EVENT_FIELDS.SOURCE.v));
            }
            
            if ("New User".equals(v.get(EVENT_FIELDS.TYPE.v))) {
                v.put(EVENT_FIELDS.TEXT.v, v.get(EVENT_FIELDS.USER.v) + " registered");
            }
        }
        
        return result;
    }
}

