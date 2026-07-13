package com.aiplatform.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class JupyterSsoTicketService {
    private final JdbcTemplate jdbc;
    private final String platformBaseUrl;

    public JupyterSsoTicketService(
            JdbcTemplate jdbc,
            @Value("${app.jupyterhub.platform-base-url:http://localhost:8099}") String platformBaseUrl
    ) {
        this.jdbc = jdbc;
        this.platformBaseUrl = platformBaseUrl;
    }

    public String createLaunchUrl(Long userId, String targetUrl) {
        String ticket = UUID.randomUUID() + "-" + UUID.randomUUID();
        jdbc.update("""
                        INSERT INTO jupyter_sso_ticket(ticket, user_id, target_url, used, expires_at, created_at)
                        VALUES(?, ?, ?, FALSE, ?, CURRENT_TIMESTAMP)
                        """, ticket, userId, targetUrl, LocalDateTime.now().plusMinutes(2));
        return UriComponentsBuilder.fromUriString(platformBaseUrl)
                .path("/jupyter/sso")
                .queryParam("ticket", ticket)
                .build()
                .toUriString();
    }

    @Transactional
    public Ticket consume(String ticket) {
        List<Ticket> rows = jdbc.query("""
                        SELECT user_id, target_url
                        FROM jupyter_sso_ticket
                        WHERE ticket = ? AND used = FALSE AND expires_at > CURRENT_TIMESTAMP
                        """, (rs, rowNum) -> new Ticket(rs.getLong("user_id"), rs.getString("target_url")), ticket);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("JupyterHub 登录票据无效或已过期，请返回平台重新启动实验");
        }
        int updated = jdbc.update("""
                        UPDATE jupyter_sso_ticket
                        SET used = TRUE, used_at = CURRENT_TIMESTAMP
                        WHERE ticket = ? AND used = FALSE
                        """, ticket);
        if (updated != 1) {
            throw new IllegalArgumentException("JupyterHub 登录票据已使用");
        }
        return rows.get(0);
    }

    public record Ticket(Long userId, String targetUrl) {
    }
}
