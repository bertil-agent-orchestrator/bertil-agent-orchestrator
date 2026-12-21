package bertil.orchestrator.web;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.utils.JSONUtil;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.web.exceptions.BertilQueryParameterNotFoundException;

import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class RequestData {

    private final Map<String, Deque<String>> qps;

    // The JSON body as Gson reads it: a JSON string is a String, but a boolean is a Boolean and a number a Double.
    // The front-end sends only strings, and the getters below read only strings, so any other value type is refused when it is read.
    private final Map<String, Object> postDataMap;

    // Keeps the query parameters and parses the body, so endpoints can read both. Only a JSON object body is parsed; form posts never get here, since WebServerService refuses them.
    public RequestData(Map<String, Deque<String>> qps, String postBody) throws BertilException {
        this.qps = qps;
        this.postDataMap = new HashMap<>();
        if (!StringUtil.isEmpty(postBody)) {
            // Only a JSON object has keys to read; an array or a bare value is refused rather than ignored, so the caller learns its data never arrived
            if (!postBody.trim().startsWith("{")) {
                throw new BertilBadRequestException("The request body must be a JSON object, such as {\"teamID\": \"...\"}.");
            }
            // Broken JSON is the caller's mistake, so a 400 rather than a 500
            try {
                this.postDataMap.putAll(JSONUtil.parse(postBody, Map.class));
            } catch (BertilException exception) {
                throw new BertilBadRequestException("The request body is not valid JSON.");
            }
        }
    }

    // The trimmed query parameter, or a 400 with the error message when it is missing or blank.
    public String getQueryParameter(String key, String errorMessage) throws BertilQueryParameterNotFoundException {
        String value = this.getOptionalQueryParameter(key);
        if (StringUtil.isEmpty(value)) {
            throw new BertilQueryParameterNotFoundException(errorMessage);
        }
        return value;
    }

    // The first value of the query parameter, trimmed, or null when it is missing.
    public String getOptionalQueryParameter(String key) {
        Deque<String> values = this.qps.get(key);
        return values == null ? null : values.getFirst().trim();
    }

    // The trimmed string value from the JSON body, or a 400 with the error message when it is missing or blank.
    public String getPostData(String key, String errorMessage) throws BertilBadRequestException {
        String value = this.getOptionalPostData(key);
        if (value == null) {
            throw new BertilBadRequestException(errorMessage);
        }
        return value;
    }

    // The trimmed string value from the JSON body, "" when it is blank, or a 400 with the error message when the key is missing; for values where "" means something, such as clearing a task.
    public String getPostDataOrBlank(String key, String errorMessage) throws BertilBadRequestException {
        if (this.postDataMap.get(key) == null) {
            throw new BertilBadRequestException(errorMessage);
        }
        return StringUtil.coalesce(this.getOptionalPostData(key), "");
    }

    // The trimmed string value from the JSON body, or null when it is missing or blank.
    // A value that isn't a JSON string (such as true or 42) gives a 400, since the front-end only sends strings.
    public String getOptionalPostData(String key) throws BertilBadRequestException {
        try {
            String value = (String) this.postDataMap.get(key);
            return StringUtil.isEmpty(value) ? null : value.trim();
        } catch (ClassCastException exception) {
            throw new BertilBadRequestException("The value of \"" + key + "\" in the request body must be a string, such as \"true\" or \"42\".");
        }
    }

    // The string value from the JSON body read as a boolean: "true" or "false"; a 400 with the error message when it is missing, or a 400 when it is anything else (such as "yes").
    public boolean getPostDataAsBoolean(String key, String errorMessage) throws BertilBadRequestException {
        String value = this.getPostData(key, errorMessage);
        if (value.equals("true")) {
            return true;
        }
        if (value.equals("false")) {
            return false;
        }
        throw new BertilBadRequestException("The value of \"" + key + "\" must be \"true\" or \"false\", not \"" + value + "\".");
    }

    // The string value from the JSON body read as a boolean, "true" or "false", or null when it is missing or blank; a 400 when it is anything else (such as "yes").
    public Boolean getOptionalPostDataAsBoolean(String key) throws BertilBadRequestException {
        String value = this.getOptionalPostData(key);
        if (value == null) {
            return null;
        }
        if (value.equals("true")) {
            return true;
        }
        if (value.equals("false")) {
            return false;
        }
        throw new BertilBadRequestException("The value of \"" + key + "\" must be \"true\" or \"false\", not \"" + value + "\".");
    }

    // The string value from the JSON body read as an integer, such as "42"; a 400 with the error message when it is missing, or a 400 when it isn't a whole number.
    public int getPostDataAsInteger(String key, String errorMessage) throws BertilBadRequestException {
        Integer value = this.getOptionalPostDataAsInteger(key);
        if (value == null) {
            throw new BertilBadRequestException(errorMessage);
        }
        return value;
    }

    // The string value from the JSON body read as an integer, or null when it is missing or blank; a 400 when it isn't a whole number.
    public Integer getOptionalPostDataAsInteger(String key) throws BertilBadRequestException {
        String value = this.getOptionalPostData(key);
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new BertilBadRequestException("The value of \"" + key + "\" must be a whole number, not \"" + value + "\".");
        }
    }

}
