package com.careerradar.infrastructure.config;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Converts Keycloak JWT claims (realm_access.roles) into Spring Security ROLE_* authorities
 * while preserving the Keycloak 'sub' claim as the principal name.
 */
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final String REALM_ACCESS_CLAIM = "realm_access";
    private static final String ROLES_KEY = "roles";
    private static final String ROLE_PREFIX = "ROLE_";

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Collection<GrantedAuthority> authorities = extractRealmRoles(jwt);
        String principalName = jwt.getSubject();
        return new JwtAuthenticationToken(jwt, authorities, principalName);
    }

    public Collection<GrantedAuthority> extractRealmRoles(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        Object realmAccessClaim = jwt.getClaim(REALM_ACCESS_CLAIM);
        if (!(realmAccessClaim instanceof Map<?, ?> realmAccess)) {
            return authorities;
        }

        Object rolesObj = realmAccess.get(ROLES_KEY);
        if (!(rolesObj instanceof Collection<?> roles)) {
            return authorities;
        }

        for (Object roleObj : roles) {
            if (roleObj instanceof String role && !role.isBlank()) {
                String normalized = role.trim().toUpperCase(Locale.ROOT);
                String authorityName = normalized.startsWith(ROLE_PREFIX)
                        ? normalized
                        : ROLE_PREFIX + normalized;
                authorities.add(new SimpleGrantedAuthority(authorityName));
            }
        }
        return authorities;
    }
}
