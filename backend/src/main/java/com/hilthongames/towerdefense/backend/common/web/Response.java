package com.hilthongames.towerdefense.backend.common.web;

public record Response(int status, Object body) {
    public static Response ok(final Object body) {
        return new Response(200, body);
    }

    public static Response created(final Object body) {
        return new Response(201, body);
    }

    public static Response noContent() {
        return new Response(204, null);
    }
}
