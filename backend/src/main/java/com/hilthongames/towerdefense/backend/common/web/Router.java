package com.hilthongames.towerdefense.backend.common.web;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.Permission;

/**
 * Maps a method and path such as {@code GET /v1/runs/{run}} to a handler. Which
 * method you use to add a
 * route decides who may call it, so a route can never be open by accident.
 */
public final class Router {
    @FunctionalInterface
    public interface Handler {
        Result<Response> handle(Request request);
    }

    sealed interface Access {
    }

    /** Anyone. */
    record Open(boolean limited) implements Access {

    }

    /** A signed-in player. */
    record Player() implements Access {
    }

    /** Signed-in staff or the admin key; a null permission means any of them. */
    record Admin(Permission permission) implements Access {
    }

    record Route(String method, String pattern, Access access, Handler handler) {
    }

    record Match(Route route, Map<String, String> path) {
    }

    private final List<Route> routes = new ArrayList<>();

    public void open(final String method, final String pattern, final Handler handler) {
        routes.add(new Route(method, pattern, new Open(false), handler));
    }

    /**
     * Open to anyone, with a limited number of calls per client address; for
     * sign-in.
     */
    public void openLimited(String method, String pattern, Handler handler) {
        routes.add(new Route(method, pattern, new Open(true), handler));
    }

    public void player(String method, String pattern, Handler handler) {
        routes.add(new Route(method, pattern, new Player(), handler));
    }

    public void admin(Permission permission, String method, String pattern, Handler handler) {
        routes.add(new Route(method, pattern, new Admin(permission), handler));
    }

    public void anyStaff(String method, String pattern, Handler handler) {
        routes.add(new Route(method, pattern, new Admin(null), handler));
    }

    /**
     * The route for a path, or null; fixed text goes before a placeholder, so
     * /staff/me beats /staff/{id}. HEAD is answered by the route for GET.
     */
    Match find(String method, String path) {
        String wanted = method.equals("HEAD") ? "GET" : method;
        return all(path).stream().filter(m -> m.route().method().equals(wanted))
                .min((a, b) -> Integer.compare(a.path().size(), b.path().size())).orElse(null);
    }

    /** The methods a path supports, in alphabetical order; empty when there is no such path. */
    SortedSet<String> methods(String path) {
        SortedSet<String> methods = all(path).stream().map(m -> m.route().method())
                .collect(Collectors.toCollection(TreeSet::new));
        if (methods.contains("GET")) {
            methods.add("HEAD");
        }
        return methods;
    }

    private List<Match> all(String path) {
        List<Match> found = new ArrayList<>();
        String[] actual = path.split("/", -1);
        for (Route route : routes) {
            Map<String, String> params = match(route.pattern().split("/", -1), actual);
            if (params != null) {
                found.add(new Match(route, params));
            }
        }
        return found;
    }

    private static Map<String, String> match(String[] pattern, String[] actual) {
        if (pattern.length != actual.length) {
            return null;
        }
        Map<String, String> params = new HashMap<>();
        for (int i = 0; i < pattern.length; i++) {
            if (pattern[i].startsWith("{") && pattern[i].endsWith("}")) {
                if (actual[i].isEmpty()) {
                    return null;
                }
                params.put(pattern[i].substring(1, pattern[i].length() - 1), actual[i]);
            } else if (!pattern[i].equals(actual[i])) {
                return null;
            }
        }
        return params;
    }
}
