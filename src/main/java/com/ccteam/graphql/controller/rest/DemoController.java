/*
 * Copyright (c) 2026 by Yann39
 *
 * This file is part of CCTeam GraphQL application.
 *
 * CCTeam GraphQL is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * CCTeam GraphQL is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with CCTeam GraphQL. If not, see <http://www.gnu.org/licenses/>.
 *
 */

package com.ccteam.graphql.controller.rest;

import com.ccteam.graphql.config.demo.DemoProperties;
import com.ccteam.graphql.config.security.JWTTokenUtils;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * REST controller of the demo instance, only exists when {@code ct.demo.enabled} is set.
 *
 * @author yann39
 * @since 1.4.0
 */
@RestController
@ConditionalOnProperty(prefix = "ct.demo", name = "enabled", havingValue = "true")
@Slf4j
public class DemoController {

    public static final String DEMO_LOGIN_PATH = "/rest/demoLogin";

    private final DemoProperties demoProperties;
    private final MemberRepository memberRepository;
    private final JWTTokenUtils jwtTokenUtils;

    public DemoController(DemoProperties demoProperties, MemberRepository memberRepository, JWTTokenUtils jwtTokenUtils) {
        this.demoProperties = demoProperties;
        this.memberRepository = memberRepository;
        this.jwtTokenUtils = jwtTokenUtils;
    }

    /**
     * Log in as the demo account, without passcode, OTP or device verification.
     * <p>
     * The token is only issued if the configured account has the {@code ROLE_DEMO} role, so a configuration mistake can
     * never hand out a token of a real (writing) account.
     *
     * @return One of the following responses :
     * <ul>
     *   <li>200 Ok with the JWT token and the e-mail address of the demo account</li>
     *   <li>503 Service Unavailable if the demo account does not exist or does not have the {@code ROLE_DEMO} role</li>
     * </ul>
     */
    @PostMapping(DEMO_LOGIN_PATH)
    public ResponseEntity<DemoLoginResponse> demoLogin() {
        log.info("Call to demoLogin REST endpoint");

        final Optional<Member> member = memberRepository.findWithParticipationsByEmail(demoProperties.getEmail());
        if (member.isEmpty() || member.get().getRole() != Member.Role.ROLE_DEMO) {
            log.error("Demo account {} not found or without the {} role, check the ct.demo.email property and the demo data",
                    demoProperties.getEmail(), Member.Role.ROLE_DEMO);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        final String email = member.get().getEmail();
        final String jwtToken = jwtTokenUtils.generateToken(email, Member.Role.ROLE_DEMO.name());
        return ResponseEntity.ok(new DemoLoginResponse(jwtToken, email));
    }

    /**
     * Response of {@link #demoLogin()}: the token, and the e-mail address the client needs to load the member.
     */
    public record DemoLoginResponse(String jwtToken, String email) {
    }

}
