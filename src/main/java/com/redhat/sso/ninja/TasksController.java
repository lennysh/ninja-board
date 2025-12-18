package com.redhat.sso.ninja;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonGenerationException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.base.Joiner;
import com.redhat.sso.ninja.Database2.TASK_FIELDS;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Task management controller
 */
@Path("/api")
@ApplicationScoped
public class TasksController {
    private static final Logger log = Logger.getLogger(TasksController.class);
    
    @Inject
    Database2 database;
    
    @Inject
    Config config;
    
    @Inject
    ObjectMapper objectMapper;
    
    @POST
    @Path("/tasks")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.TEXT_PLAIN)
    public Response newTask(Map<String, Object> data) throws JsonGenerationException, JsonMappingException, IOException {
        log.info("NewTask:: [POST] /tasks");
        log.debug("data = " + data);
        
        Map<String, String> task = new HashMap<>();
        for (Entry<String, Object> e : data.entrySet()) {
            task.put(e.getKey(), String.valueOf(e.getValue()));
        }
        task.put("list", "todo"); // start every task on the todo list
        
        task.put(TASK_FIELDS.UID.v, UUID.randomUUID().toString());
        task.put(TASK_FIELDS.ID.v, config.getNextTaskNum());
        database.getTasks().add(task);
        
        database.save();
        
        return Response.status(200).entity(task.get(TASK_FIELDS.ID.v)).build();
    }
    
    @GET
    @Path("/tasks")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getTasks() throws JsonGenerationException, JsonMappingException, IOException {
        log.info("GetTasks:: [GET] /tasks");
        
        Map<String, List<Map<String, String>>> boards = new HashMap<>();
        List<Map<String, String>> tasks = database.getTasks();
        for (Map<String, String> task : tasks) {
            String list = task.get(TASK_FIELDS.LIST.v);
            log.debug("getTasks():: task key = " + list);
            log.debug("task " + task.get("id") + " list name = " + list);
            
            if (!boards.containsKey(list))
                boards.put(list, new ArrayList<>());
            boards.get(list).add(task);
        }
        
        return Response.ok().type(MediaType.APPLICATION_JSON)
                .entity(objectMapper.writeValueAsString(boards)).build();
    }
    
    @POST
    @Path("/tasks/{taskId}/delete")
    @Produces(MediaType.TEXT_PLAIN)
    public Response deleteTask(@PathParam("taskId") String taskId) throws JsonGenerationException, JsonMappingException, IOException {
        log.info("DeleteTask:: [POST] /tasks/" + taskId + "/delete");
        for (Map<String, String> task : database.getTasks()) {
            if (taskId.equals(task.get(TASK_FIELDS.ID.v))) {
                database.getTasks().remove(task);
                database.save();
                return Response.ok().build();
            }
        }
        return Response.serverError().build();
    }
    
    @POST
    @Path("/tasks/{taskId}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.TEXT_PLAIN)
    public Response updateTask(@PathParam("taskId") String taskId, Map<String, Object> updates)
            throws JsonGenerationException, JsonMappingException, IOException {
        log.info("UpdateTask:: [POST] /tasks/" + taskId);
        
        log.debug("request data = " + updates);
        
        String targetListId = null;
        if (updates.containsKey("list")) {
            targetListId = ((String) (updates.get("list"))).replaceAll("_", "");
        }
        
        for (Map<String, String> task : database.getTasks()) {
            if (taskId.equals(task.get(TASK_FIELDS.ID.v))) {
                
                log.debug(taskId + ":: Found - updating properties...");
                for (Entry<String, Object> e : updates.entrySet()) {
                    if (!e.getKey().equals("list")) {
                        log.debug(taskId + ":: saving key=" + e.getKey() + ", value=" + e.getValue());
                        task.put(e.getKey(), String.valueOf(e.getValue()));
                    }
                }
                
                if (null != targetListId) {
                    log.debug(taskId + ":: Adding to list: " + targetListId);
                    task.put(TASK_FIELDS.LIST.v, targetListId);
                }
            }
        }
        
        database.save();
        
        return Response.ok().build();
    }
    
    @DELETE
    @Path("/tasks/{taskId}/labels/{label}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response removeLabel(@PathParam("taskId") String taskId, @PathParam("label") String label)
            throws JsonGenerationException, JsonMappingException, IOException {
        log.info("RemoveLabel:: [DELETE] /tasks/" + taskId + "/labels/" + label);
        for (Map<String, String> task : database.getTasks()) {
            if (taskId.equals(task.get(TASK_FIELDS.ID.v))) {
                
                if (!task.containsKey(TASK_FIELDS.LABELS.v))
                    task.put(TASK_FIELDS.LABELS.v, "");
                
                String f = task.get(TASK_FIELDS.LABELS.v);
                
                List<String> newList = new ArrayList<>();
                for (String x : f.split(",")) {
                    if (!label.equals(x) && !"".equals(x)) {
                        newList.add(x);
                    }
                }
                task.put(TASK_FIELDS.LABELS.v, Joiner.on(",").skipNulls().join(newList));
                
            }
        }
        database.save();
        return Response.ok().build();
    }
    
    @POST
    @Path("/tasks/{taskId}/labels/{label}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response addLabel(@PathParam("taskId") String taskId, @PathParam("label") String label)
            throws JsonGenerationException, JsonMappingException, IOException {
        log.info("addLabel:: [POST] /tasks/" + taskId + "/labels/" + label);
        for (Map<String, String> task : database.getTasks()) {
            if (taskId.equals(task.get(TASK_FIELDS.ID.v))) {
                
                if (!task.containsKey(TASK_FIELDS.LABELS.v))
                    task.put(TASK_FIELDS.LABELS.v, "");
                
                String f = task.get(TASK_FIELDS.LABELS.v);
                List<String> split = new ArrayList<>();
                for (String x : f.split(","))
                    split.add(x);
                split.add(label);
                task.put(TASK_FIELDS.LABELS.v, Joiner.on(",").join(split));
                
            }
        }
        database.save();
        return Response.ok().build();
    }
}

