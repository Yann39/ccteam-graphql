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

package com.ccteam.graphql.service;

import com.ccteam.graphql.entities.Member;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;

import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    private static final String EMAIL = "jane@example.com";

    @Mock
    private JavaMailSender sender;
    @InjectMocks
    private MailService service;

    private final MimeMessage message = new MimeMessage((Session) null);
    private final Member member = member(1L, EMAIL);

    @BeforeEach
    void setUp() {
        when(sender.createMimeMessage()).thenReturn(message);
        member.setOtp("0042");
    }

    @Test
    void registration_email_carries_the_otp() throws Exception {
        service.sendRegistrationEmail(member);

        assertSentWithOtp();
    }

    @Test
    void delete_account_email_carries_the_otp() throws Exception {
        service.sendDeleteAccountRequestOtpEmail(member);

        assertSentWithOtp();
    }

    private void assertSentWithOtp() throws Exception {
        verify(sender).send(message);
        assertThat(message.getRecipients(Message.RecipientType.TO)).containsExactly(new InternetAddress(EMAIL));
        assertThat(message.getContent().toString()).contains("Bonjour Jane", "<b>0042</b>");
    }

}
