package com.redhat.sso.ninja.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RegExHelper {
    public static String extract(String text, String regex, int group) {
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(group);
        }
        return null;
    }
}

