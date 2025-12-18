package com.redhat.sso.ninja;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.Lists;
import com.redhat.sso.ninja.utils.RegExHelper;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Controller that provides features to triage support calls from end users
 */
@Path("/api/support")
@ApplicationScoped
public class SupportController {
    private static final Logger log = Logger.getLogger(SupportController.class);
    
    @Inject
    Database2 database;
    
    @Inject
    Config config;
    
    @Inject
    ObjectMapper objectMapper;
    
    public String getTrelloApiKey() {
        return System.getenv("TRELLO_API_KEY");
    }
    
    public String getTrelloApiToken() {
        return System.getenv("TRELLO_API_TOKEN");
    }
    
    /** Representation of a Trello Activity, such as cards moved and when */
    public static class Activity {
        private boolean isDone;
        private String whenDone;
        
        public Boolean isDone() {
            return isDone;
        }
        
        public String getWhenDone() {
            return whenDone;
        }
        
        public void setDone(boolean done) {
            this.isDone = done;
        }
        
        public void setWhenDone(String whenDone) {
            this.whenDone = whenDone;
        }
    }
    
    /** Representation of a Trello Board */
    public static class Board {
        private String id;
        private String name;
        private String shortUrl;
        
        public String getId() {
            return id;
        }
        
        public void setId(String id) {
            this.id = id;
        }
        
        public String getName() {
            return name;
        }
        
        public void setName(String name) {
            this.name = name;
        }
        
        public String getShortUrl() {
            return shortUrl;
        }
        
        public void setShortUrl(String shortUrl) {
            this.shortUrl = shortUrl;
        }
    }
    
    /** Representation of a Trello Card */
    public static class Card {
        private String id, name, shortId, boardId, boardShortId, boardName, trelloId, expectedPoints, listId, listName;
        private boolean completed, hasCardDupeRecord, hasCardUserDupeRecord;
        private String completedDate;
        private List<Member> members;
        
        // Getters and setters
        public String getId() {
            return id;
        }
        
        public void setId(String id) {
            this.id = id;
        }
        
        public String getName() {
            return name;
        }
        
        public void setName(String name) {
            this.name = name;
        }
        
        public String getShortId() {
            return shortId;
        }
        
        public void setShortId(String shortId) {
            this.shortId = shortId;
        }
        
        public String getBoardId() {
            return boardId;
        }
        
        public void setBoardId(String boardId) {
            this.boardId = boardId;
        }
        
        public String getBoardShortId() {
            return boardShortId;
        }
        
        public void setBoardShortId(String boardShortId) {
            this.boardShortId = boardShortId;
        }
        
        public String getBoardName() {
            return boardName;
        }
        
        public void setBoardName(String boardName) {
            this.boardName = boardName;
        }
        
        public String getTrelloId() {
            return trelloId;
        }
        
        public void setTrelloId(String trelloId) {
            this.trelloId = trelloId;
        }
        
        public String getExpectedPoints() {
            return expectedPoints;
        }
        
        public void setExpectedPoints(String expectedPoints) {
            this.expectedPoints = expectedPoints;
        }
        
        public String getListId() {
            return listId;
        }
        
        public void setListId(String listId) {
            this.listId = listId;
        }
        
        public String getListName() {
            return listName;
        }
        
        public void setListName(String listName) {
            this.listName = listName;
        }
        
        public boolean getCompleted() {
            return completed;
        }
        
        public void setCompleted(boolean completed) {
            this.completed = completed;
        }
        
        public boolean getHasCardDupeRecord() {
            return hasCardDupeRecord;
        }
        
        public void setHasCardDupeRecord(boolean hasCardDupeRecord) {
            this.hasCardDupeRecord = hasCardDupeRecord;
        }
        
        public boolean getHasCardUserDupeRecord() {
            return hasCardUserDupeRecord;
        }
        
        public void setHasCardUserDupeRecord(boolean hasCardUserDupeRecord) {
            this.hasCardUserDupeRecord = hasCardUserDupeRecord;
        }
        
        public String getCompletedDate() {
            return completedDate;
        }
        
        public void setCompletedDate(String completedDate) {
            this.completedDate = completedDate;
        }
        
        public List<Member> getMembers() {
            return members;
        }
        
        public void setMembers(List<Member> members) {
            this.members = members;
        }
    }
    
    public static class Member {
        private String id, name, username;
        
        public String getId() {
            return id;
        }
        
        public void setId(String id) {
            this.id = id;
        }
        
        public String getName() {
            return name;
        }
        
        public void setName(String name) {
            this.name = name;
        }
        
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
    }
    
    @GET
    @Path("/trello/{username}/card/{cardShortId}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response trelloCard(@PathParam("username") String redHatUserId, @PathParam("cardShortId") String cardShortId) {
        redHatUserId = redHatUserId.toLowerCase();
        log.info("/trello/" + redHatUserId + "/card/" + cardShortId);
        
        Map<String, String> userInfo = database.getUsers().get(redHatUserId);
        
        if (null == userInfo)
            return Response.serverError().entity("User '" + redHatUserId + "' not found in database").build();
        
        String trelloId = userInfo.get("trelloId");
        
        // TODO: Implement full Trello API integration
        // For now, return a placeholder response
        Card card = new Card();
        card.setShortId(cardShortId);
        card.setTrelloId(trelloId);
        card.setName("Trello Card " + cardShortId);
        card.setCompleted(false);
        
        card = populateDupeCheck(card, trelloId);
        card = populateExpectedPoints(card);
        
        return Response.status(200)
                .header("Access-Control-Allow-Origin", "*")
                .header("Cache-Control", "no-store, must-revalidate, no-cache, max-age=0")
                .header("Pragma", "no-cache")
                .entity(Lists.newArrayList(card))
                .build();
    }
    
    @GET
    @Path("/trello/{username}/cards")
    @Produces(MediaType.APPLICATION_JSON)
    public Response trelloCards(@PathParam("username") String username,
                                 @QueryParam("daysOld") String daysOld,
                                 @QueryParam("list") String list,
                                 @QueryParam("org") String org) {
        username = username.toLowerCase();
        log.info("/trello/" + username + "/cards/");
        
        // TODO: Implement full Trello API integration
        List<Card> cards = new ArrayList<>();
        
        return Response.status(200)
                .header("Access-Control-Allow-Origin", "*")
                .header("Cache-Control", "no-store, must-revalidate, no-cache, max-age=0")
                .header("Pragma", "no-cache")
                .entity(cards)
                .build();
    }
    
    @GET
    @Path("/user/{userId}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response userSupport(@PathParam("userId") String redHatUserId) {
        log.info("/support/user/" + redHatUserId);
        
        Map<String, Map<String, String>> dbUsers = database.getUsers();
        
        Map<String, Object> result = new HashMap<>();
        
        Map<String, String> dbUserInfo = dbUsers.get(redHatUserId);
        if (null == dbUserInfo)
            return Response.serverError().entity("User '" + redHatUserId + "' not found in database").build();
        
        Map<String, Integer> userPoints = database.getScoreCards().get(redHatUserId);
        
        result.put("username", redHatUserId);
        result.put("displayName", dbUserInfo.get("displayName"));
        result.put("geo", dbUserInfo.get("geo"));
        result.put("level", dbUserInfo.get("level"));
        result.put("levelChanged", dbUserInfo.get("levelChanged"));
        result.put("email", dbUserInfo.get("email"));
        result.put("trello_username", dbUserInfo.get("trelloId"));
        result.put("github_username", dbUserInfo.get("githubId"));
        result.put("gitlab_username", redHatUserId);
        result.put("points", userPoints);
        
        return Response.status(200)
                .header("Access-Control-Allow-Origin", "*")
                .header("Cache-Control", "no-store, must-revalidate, no-cache, max-age=0")
                .header("Pragma", "no-cache")
                .entity(result)
                .build();
    }
    
    public Card populateDupeCheck(Card card, String trelloId) {
        for (String d : database.getPointsDuplicateChecker()) {
            if (d.startsWith("TR" + card.getId())) {
                card.setHasCardDupeRecord(true);
            }
            if (d.equals("TR" + card.getId() + "." + trelloId)) {
                card.setHasCardUserDupeRecord(true);
            }
        }
        return card;
    }
    
    public Card populateExpectedPoints(Card card) {
        String expectedPoints = RegExHelper.extract(card.getName(), "\\(([0-9]+)\\)", 1);
        card.setExpectedPoints(expectedPoints != null ? expectedPoints : "1");
        return card;
    }
}

