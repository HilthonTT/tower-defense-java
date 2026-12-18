package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.auth.Permission;
import java.util.Set;

/** What staff get after signing in: a token, who it belongs to and what they may do. */
public record Session(String token, int expiresInMinutes, Account account, Set<Permission> permissions) {
}
