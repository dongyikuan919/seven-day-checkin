package io.github.dongyikuan919.checkin;

import javax.servlet.http.HttpServletRequest;

@FunctionalInterface
public interface CheckInUserResolver {
    /** Returns the authenticated user's stable ID, or null if no user is authenticated. */
    String resolveUserId(HttpServletRequest request);
}
