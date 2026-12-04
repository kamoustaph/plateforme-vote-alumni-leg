package sn.alumnileg.vote.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import sn.alumnileg.vote.service.ApiException;

public final class CurrentUser {

    private CurrentUser() { }

    public static String adminUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) throw ApiException.forbidden("FORBIDDEN", "Accès refusé.");
        return auth.getName();
    }

    public static Long voterId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) throw ApiException.forbidden("FORBIDDEN", "Accès refusé.");
        return Long.valueOf(auth.getName());
    }
}
