package com.redhat.sso.ninja;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.EnumUtils;
import org.apache.poi.hssf.usermodel.HSSFRow;
import org.apache.poi.hssf.usermodel.HSSFSheet;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.base.Joiner;
import com.google.common.collect.Lists;
import com.redhat.sso.ninja.utils.MapBuilder;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * REST controller that exposes methods to export data from the system (events, scorecards etc..) in various formats (csv, json etc...)
 */
@Path("/api")
@jakarta.enterprise.context.ApplicationScoped
public class ExportController {
    private static final Logger log = Logger.getLogger(ExportController.class);
    
    @Inject
    Database2 database;
    
    @Inject
    ManagementController managementController;
    
    @Inject
    ObjectMapper objectMapper;
    
    enum Format {
        csv, json, xls
    }
    
    /* Comparator to order the header and fields of the exported data */
    public static class HeaderComparator implements Comparator<String> {
        List<String> order;
        
        public HeaderComparator(String[] orderOfItems) {
            order = Lists.newArrayList(orderOfItems);
        }
        
        public int compare(String o1, String o2) {
            if (!o1.equals(o2))
                return getOrder(o1) - getOrder(o2);
            return 0;
        }
        
        public int getOrder(String hdr) {
            for (String orderMatcher : order) {
                if (hdr.toLowerCase().contains(orderMatcher))
                    return order.indexOf(orderMatcher);
            }
            return -1;
        }
    }
    
    // Admin UI: Used to export the list of events for support purposes
    @GET
    @Path("/events/export/{format}")
    public Response exportEvents(@PathParam("format") String format) throws IOException {
        // Get all events directly from database
        List<Map<String, String>> data = new ArrayList<>(database.getEvents());
        
        Set<String> headerset = new HashSet<>();
        for (Map<String, String> row : data)
            headerset.addAll(row.keySet());
        List<String> headers = new ArrayList<>();
        headers.addAll(headerset);
        
        // Sort the data columns
        headers.sort(new HeaderComparator(new String[]{"timestamp", "type", "text", "user"}));
        
        Map<String, String> dataHeaderMapping = new MapBuilder<String, String>().build();
        
        // export the data
        return writeExportFile("Events", format, headers, data, dataHeaderMapping);
    }
    
    // Admin UI: Used to export the list of user/scorecards support or reporting purposes
    @GET
    @Path("/scorecards/export/{format}")
    public Response exportScorecards(@PathParam("format") String format) throws IOException {
        if (!EnumUtils.isValidEnum(Format.class, format))
            throw new RuntimeException("format must be in " + Joiner.on(",").join(EnumUtils.getEnumList(Format.class)));
        
        List<String> headers = new ArrayList<>();
        String jsonToOutput = (String) managementController.getScorecards().getEntity();
        
        // Convert data back from datatables json format back to a flatter format for exporting
        Map<String, List<Map<String, Object>>> result = objectMapper.readValue(jsonToOutput,
                new TypeReference<Map<String, List<Map<String, Object>>>>() {
                });
        List<Map<String, Object>> dataRaw = result.get("data");
        
        // Manage Columns (and their data field name)
        List<Map<String, Object>> columnsRaw = result.get("columns");
        Map<String, String> dataHeaderMapping = new HashMap<>();
        for (Map<String, Object> column : columnsRaw) {
            String header = (String) column.get("title");
            dataHeaderMapping.put(header, (String) column.get("data"));
            headers.add(header);
        }
        headers.add("id");
        
        // Normalize the data into a single map/row
        // flatten the data from a Map of String->Object to String->String
        List<Map<String, String>> data = new ArrayList<>();
        for (Map<String, Object> dataItem : dataRaw) {
            Map<String, String> entry = new HashMap<>();
            for (Entry<String, Object> die : dataItem.entrySet()) {
                entry.put(die.getKey(), String.valueOf(die.getValue()));
            }
            data.add(entry);
        }
        
        for (Map<String, String> d : data) {
            Map<String, String> userInfo = database.getUsers().get(d.get("id"));
            if (userInfo != null) {
                for (Entry<String, String> e : userInfo.entrySet()) {
                    if (e.getKey().equals("email") || e.getKey().endsWith("Id")) {
                        if (!headers.contains(e.getKey()))
                            headers.add(e.getKey());
                        d.put(e.getKey(), userInfo.get(e.getKey()));
                    }
                }
            }
        }
        
        // Sort the data columns
        Collections.sort(headers, new HeaderComparator(
                new String[]{"id", "name", "email", "belt", "total", "points", "github", "gitlab", "trello", "thought"}));
        
        // Sort the data rows by Total Points
        Collections.sort(data, new Comparator<Map<String, String>>() {
            public int compare(Map<String, String> o1, Map<String, String> o2) {
                return Integer.parseInt(o2.get("total")) - Integer.parseInt(o1.get("total"));
            }
        });
        
        // export the data
        return writeExportFile("Scorecards", format, headers, data, dataHeaderMapping);
    }
    
    public Response writeExportFile(String type, String format, List<String> headers, List<Map<String, String>> data,
            Map<String, String> dataHeaderMapping) {
        File file = new File(type + "." + format.toLowerCase());
        try {
            switch (Format.valueOf(format)) {
            case json:
                writeStringAndClose(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data), file);
                break;
                
            case csv:
                StringBuffer sb = new StringBuffer();
                
                for (String header : headers)
                    sb.append(header).append(",");
                sb.append("\n");
                
                for (Map<String, String> e : data) {
                    for (String header : headers) {
                        String headerField = dataHeaderMapping.containsKey(header) ? dataHeaderMapping.get(header)
                                : header;
                        sb.append(e.containsKey(headerField) ? e.get(headerField) : "").append(",");
                    }
                    sb.append("\n");
                }
                writeStringAndClose(sb.toString(), file);
                break;
                
            case xls:
                HSSFWorkbook wb = new HSSFWorkbook();
                HSSFSheet s = wb.createSheet(type);
                
                HSSFRow row = s.createRow(0);
                for (int i = 0; i < headers.size(); i++) {
                    row.createCell(i).setCellValue(headers.get(i));
                }
                
                int rowCount = 1;
                for (Map<String, String> e : data) {
                    row = s.createRow(rowCount);
                    for (int i = 0; i < headers.size(); i++) {
                        String header = headers.get(i);
                        String headerName = dataHeaderMapping.containsKey(header) ? dataHeaderMapping.get(header)
                                : header;
                        row.createCell(i).setCellValue(e.containsKey(headerName) ? e.get(headerName) : "");
                    }
                    rowCount = rowCount + 1;
                }
                
                FileOutputStream fileOS = new FileOutputStream(file);
                wb.write(fileOS);
                fileOS.flush();
                fileOS.close();
                break;
            }
            return Response.ok(file, MediaType.APPLICATION_OCTET_STREAM)
                    .header("Content-Disposition", "attachment; filename=\"" + file.getName() + "\"").build();
        } catch (Exception e) {
            log.error("Failed to export file", e);
        }
        return Response.serverError().build();
    }
    
    private File writeStringAndClose(String toWrite, File file) throws IOException {
        FileOutputStream fileOS = new FileOutputStream(file);
        IOUtils.write(toWrite, fileOS, "UTF-8");
        IOUtils.closeQuietly(fileOS);
        return file;
    }
}

