package it.atelierdauria.utenti.controller;

import java.util.Map;

public record JsonApiResource(String type, String id, Map<String, Object> attributes) {
}
