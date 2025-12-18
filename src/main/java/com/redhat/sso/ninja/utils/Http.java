package com.redhat.sso.ninja.utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Map;
import java.util.Map.Entry;

import org.jboss.logging.Logger;

public class Http {
    private static final Logger log = Logger.getLogger(Http.class);
    public static boolean loggingEnabled = true;
    
    public static class Response {
        public Response(int responseCode, String response) {
            this.responseCode = responseCode;
            this.response = response;
        }
        
        public int responseCode;
        public String response;
        
        public int getResponseCode() {
            return responseCode;
        }
        
        public String getString() {
            return response;
        }
    }
    
    public static Response get(String url) {
        return http("GET", url, null, null);
    }
    
    public static Response get(String url, Map<String, String> headers) {
        return http("GET", url, null, headers);
    }
    
    public static Response post(String url, String data) {
        return http("POST", url, data, null);
    }
    
    public static Response post(String url, String data, Map<String, String> headers) {
        return http("POST", url, data, headers);
    }
    
    public static Response delete(String url) {
        return http("DELETE", url, null, null);
    }
    
    public static synchronized Response http(String method, String url, String data, Map<String, String> headers) {
        try {
            URI uri = new URI(url);
            HttpURLConnection cnn = (HttpURLConnection) uri.toURL().openConnection();
            cnn.setRequestMethod(method.toUpperCase());
            
            if (headers != null) {
                for (Entry<String, String> e : headers.entrySet()) {
                    cnn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            
            if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) && null != data) {
                cnn.setDoOutput(true);
                OutputStream os = cnn.getOutputStream();
                os.write(data.getBytes());
                os.flush();
            }
            
            Response response = buildResponse(cnn);
            
            if (loggingEnabled)
                log.info("Http call '" + method + "' to '" + url + "'"
                        + (null != data ? " (with data length of " + data.length() + " characters)" : "")
                        + " - ResponseCode: " + response.responseCode);
            
            cnn.disconnect();
            return response;
        } catch (URISyntaxException e) {
            log.error("Invalid URI: " + url, e);
            return new Response(400, "Invalid URI");
        } catch (IOException e) {
            log.error("Failure to make call '" + method + "' to '" + url + "'"
                    + (null != data ? " (with data length of " + data.length() + " characters)" : ""));
            log.error("Http library mis-handled the http response most likely - see exception message: " + e.getMessage());
            return new Response(504, "Connection Timeout");
        }
    }
    
    private static Response buildResponse(HttpURLConnection cnn) throws IOException {
        int responseCode = cnn.getResponseCode();
        StringBuffer response = new StringBuffer();
        if (200 == responseCode || responseCode >= 200 && responseCode < 300) {
            BufferedReader in = new BufferedReader(new InputStreamReader(cnn.getInputStream()));
            String inputLine;
            while ((inputLine = in.readLine()) != null)
                response.append(inputLine);
            in.close();
        } else {
            // Try to read error stream
            try (BufferedReader in = new BufferedReader(new InputStreamReader(cnn.getErrorStream()))) {
                String inputLine;
                while ((inputLine = in.readLine()) != null)
                    response.append(inputLine);
            } catch (Exception e) {
                // Ignore
            }
        }
        return new Response(responseCode, response.toString());
    }
}

