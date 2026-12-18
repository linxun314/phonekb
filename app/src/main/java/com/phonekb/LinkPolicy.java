package com.phonekb;

/** Manual selection takes precedence over a late auto-connect callback. */
final class LinkPolicy {
    private LinkPolicy() {}

    static boolean accepts(Object selected, Object incoming) {
        return incoming != null && (selected == null || selected.equals(incoming));
    }

    static boolean inProgress(Object requested, Object selected) {
        return selected != null && selected.equals(requested);
    }

    static boolean alreadyConnected(Object requested, Object host, boolean connected) {
        return connected && requested != null && requested.equals(host);
    }

    static boolean current(int request, int latest, Object selected, Object target) {
        return request == latest && selected != null && selected.equals(target);
    }
}
