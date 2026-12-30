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

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PushNotificationServiceTest {

    private final PushNotificationService service = new PushNotificationService();

    @Test
    void should_stay_disabled_on_the_demo_instance_even_with_a_service_account() {
        ReflectionTestUtils.setField(service, "demoInstance", true);
        ReflectionTestUtils.setField(service, "serviceAccountFile", "service-account.json");

        assertDisabled();
    }

    @Test
    void should_stay_disabled_without_service_account() {
        ReflectionTestUtils.setField(service, "serviceAccountFile", " ");

        assertDisabled();
    }

    @Test
    void an_unreadable_service_account_does_not_prevent_the_startup() {
        ReflectionTestUtils.setField(service, "serviceAccountFile", "does-not-exist.json");

        assertDisabled();
    }

    private void assertDisabled() {
        service.initialize();

        assertThat(service.isEnabled()).isFalse();
        assertThat(service.sendToTopic("news", "Title", "Body", Map.of())).isFalse();
    }

}
