package com.aiplatform.service;

import com.aiplatform.security.PlatformUserDetails;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PlatformUserDetailsService implements UserDetailsService {
    private final JdbcTemplate jdbc;

    public PlatformUserDetailsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String account = username != null && username.startsWith("student-")
                ? username.substring("student-".length())
                : username;
        List<PlatformUserDetails> users = jdbc.query("""
                        SELECT id, nickname, role, password_hash
                        FROM sys_user
                        WHERE CAST(id AS VARCHAR) = ? OR phone = ? OR qq = ?
                        ORDER BY id
                        LIMIT 1
                        """, (rs, rowNum) -> new PlatformUserDetails(
                        rs.getLong("id"),
                        rs.getString("nickname"),
                        rs.getString("role"),
                        rs.getString("password_hash")
                ), account, account, account);
        if (users.isEmpty()) {
            throw new UsernameNotFoundException("账号不存在");
        }
        return users.get(0);
    }
}
