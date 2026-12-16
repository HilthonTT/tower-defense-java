package com.hilthongames.backend.common;

import java.util.List;

import com.hilthongames.backend.common.events.EventBus;
import com.hilthongames.backend.common.web.Router;

/**
 * One business area: its own database schema, endpoints and event
 * subscriptions.
 */
public interface Module {
    String schema();

    List<String> migrations();

    void routes(Router router);

    default void subscriptions(EventBus bus) {
    }
}
