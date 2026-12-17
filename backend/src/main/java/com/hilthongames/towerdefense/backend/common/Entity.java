package com.hilthongames.towerdefense.backend.common;

import java.util.ArrayList;
import java.util.List;

import com.hilthongames.towerdefense.backend.common.events.Event;

public abstract class Entity {
    private final List<Event> events = new ArrayList<>();

    protected final void raise(Event event) {
        events.add(event);
    }

    public final List<Event> takeEvents() {
        List<Event> taken = List.copyOf(events);
        events.clear();
        return taken;
    }
}
