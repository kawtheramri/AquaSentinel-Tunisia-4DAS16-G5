package com.example.userservice.config;

import com.example.userservice.entity.RoleName;
import com.example.userservice.entity.UserStatus;
import com.example.userservice.repository.UserRepository;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** Ajoute des statistiques métier dans /actuator/info. */
@Component
public class UserInfoContributor implements InfoContributor {

    private final UserRepository users;

    public UserInfoContributor(UserRepository users) { this.users = users; }

    @Override
    public void contribute(Info.Builder builder) {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", users.count());
        stats.put("active", users.countByStatus(UserStatus.ACTIVE));
        stats.put("locked", users.countByStatus(UserStatus.LOCKED));
        Map<String, Long> byRole = new LinkedHashMap<>();
        for (RoleName r : RoleName.values()) byRole.put(r.name(), users.countByRoleName(r));
        stats.put("byRole", byRole);
        builder.withDetail("users", stats);
    }
}
