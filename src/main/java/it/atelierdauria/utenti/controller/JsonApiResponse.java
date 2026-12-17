package it.atelierdauria.utenti.controller;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JsonApiResponse(JsonApiResource data, List<JsonApiError> errors) {
    public static JsonApiResponse data(JsonApiResource resource) {
        return new JsonApiResponse(resource, null);
    }

    public static JsonApiResponse error(int status, String title, String detail) {
        return new JsonApiResponse(null, List.of(new JsonApiError(Integer.toString(status), title, detail)));
    }
}
