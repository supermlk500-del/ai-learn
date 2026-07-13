package com.aiplatform.controller;

import com.aiplatform.model.UserProfile;
import com.aiplatform.security.AuthenticatedUser;
import com.aiplatform.service.JdbcPlatformService;
import com.aiplatform.service.JupyterSsoTicketService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.util.List;

@Controller
public class JupyterSsoController {
    private final JupyterSsoTicketService ticketService;
    private final JdbcPlatformService platformService;
    private final HttpSessionSecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    public JupyterSsoController(JupyterSsoTicketService ticketService, JdbcPlatformService platformService) {
        this.ticketService = ticketService;
        this.platformService = platformService;
    }

    @GetMapping("/jupyter/sso")
    public void login(
            @RequestParam String ticket,
            HttpServletRequest request,
            HttpServletResponse response
    ) throws IOException {
        JupyterSsoTicketService.Ticket consumed = ticketService.consume(ticket);
        UserProfile user = platformService.findUserById(consumed.userId());
        AuthenticatedUser principal = new AuthenticatedUser(user.id, user.nickname, user.role);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role))
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        response.sendRedirect(consumed.targetUrl());
    }
}
