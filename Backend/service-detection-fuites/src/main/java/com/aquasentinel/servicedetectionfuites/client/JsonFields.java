package com.aquasentinel.servicedetectionfuites.client;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public final class JsonFields {

    private JsonFields() {}

    /** Accepte une liste JSON simple ou une page Spring ({ "content": [...] }). */
    public static List<JsonNode> items(JsonNode root) {
        List<JsonNode> out = new ArrayList<>();
        if (root == null) return out;
        JsonNode arr = root.isArray() ? root : root.get("content");
        if (arr != null && arr.isArray()) arr.forEach(out::add);
        return out;
    }

    public static JsonNode first(JsonNode n, String... names) {
        if (n == null) return null;
        for (String name : names) {
            JsonNode v = n.get(name);
            if (v != null && !v.isNull()) return v;
        }
        return null;
    }

    public static String text(JsonNode n, String... names) {
        JsonNode v = first(n, names);
        return v == null ? null : v.asText();
    }

    public static Double num(JsonNode n, String... names) {
        JsonNode v = first(n, names);
        if (v == null) return null;
        if (v.isNumber()) return v.asDouble();
        try {
            return Double.parseDouble(v.asText());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Long lng(JsonNode n, String... names) {
        Double d = num(n, names);
        return d == null ? null : d.longValue();
    }

    public static LocalDateTime date(JsonNode n, String... names) {
        String s = text(n, names);
        if (s == null || s.isBlank()) return null;
        try { return LocalDateTime.parse(s); } catch (Exception ignored) { }
        try { return OffsetDateTime.parse(s).toLocalDateTime(); } catch (Exception ignored) { }
        try { return LocalDate.parse(s).atStartOfDay(); } catch (Exception ignored) { }
        return null;
    }
}
