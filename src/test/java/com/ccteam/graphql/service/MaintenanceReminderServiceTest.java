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

import com.ccteam.graphql.entities.MaintenancePlan;
import com.ccteam.graphql.entities.MaintenanceReminder;
import com.ccteam.graphql.enums.MaintenanceDueStatus;
import com.ccteam.graphql.model.BikeMaintenanceView;
import com.ccteam.graphql.repository.MaintenancePlanRepository;
import com.ccteam.graphql.repository.MaintenanceReminderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static com.ccteam.graphql.TestFixtures.bike;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaintenanceReminderServiceTest {

    private static final LocalTime NOON = LocalTime.NOON;

    @Mock
    private MaintenancePlanRepository maintenancePlanRepository;
    @Mock
    private MaintenanceReminderRepository maintenanceReminderRepository;
    @Mock
    private MaintenanceService maintenanceService;
    @Mock
    private PushNotificationService pushNotificationService;
    @InjectMocks
    private MaintenanceReminderService service;

    private final MaintenancePlan plan = new MaintenancePlan();

    @BeforeEach
    void setUp() {
        plan.setBike(bike(10L, member(1L, "jane@example.com")));
        lenient().when(pushNotificationService.isEnabled()).thenReturn(true);
        lenient().when(maintenancePlanRepository.findAllWithBike()).thenReturn(List.of(plan));
    }

    @ParameterizedTest
    @EnumSource(names = {"DUE_SOON", "OVERDUE"})
    void should_send_and_stamp_the_reminder(MaintenanceDueStatus status) {
        nextDue(7L, status);
        when(pushNotificationService.sendToTopic(any(), any(), any(), any())).thenReturn(true);

        runAt(NOON);

        verify(pushNotificationService).sendToTopic(
                eq("bike-10-maintenance"),
                eq("Entretien : Yamaha R6"),
                anyString(),
                eq(Map.of("type", "bike", "id", "10")));
        final ArgumentCaptor<MaintenanceReminder> captor = ArgumentCaptor.forClass(MaintenanceReminder.class);
        verify(maintenanceReminderRepository).save(captor.capture());
        assertThat(captor.getValue().getBikeId()).isEqualTo(10L);
        assertThat(captor.getValue().getMaintenanceId()).isEqualTo(7L);
        assertThat(captor.getValue().getKind()).isEqualTo(status.name());
    }

    @Test
    void should_not_stamp_a_failed_reminder_so_it_is_retried() {
        nextDue(7L, MaintenanceDueStatus.OVERDUE);
        when(pushNotificationService.sendToTopic(any(), any(), any(), any())).thenReturn(false);

        runAt(NOON);

        verify(maintenanceReminderRepository, never()).save(any());
    }

    @Test
    void should_not_send_the_same_reminder_twice() {
        nextDue(7L, MaintenanceDueStatus.OVERDUE);
        when(maintenanceReminderRepository.existsByMaintenanceIdAndKind(7L, "OVERDUE")).thenReturn(true);

        runAt(NOON);

        verify(pushNotificationService, never()).sendToTopic(any(), any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(names = {"OK", "UNKNOWN"})
    void should_send_nothing_when_not_due(MaintenanceDueStatus status) {
        nextDue(7L, status);

        runAt(NOON);

        verify(pushNotificationService, never()).sendToTopic(any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"00:00", "08:59", "20:01"})
    void should_send_nothing_at_night(LocalTime time) {
        runAt(time);

        verifyNoInteractions(maintenancePlanRepository);
    }

    @Test
    void should_do_nothing_when_notifications_are_disabled() {
        when(pushNotificationService.isEnabled()).thenReturn(false);

        runAt(NOON);

        verifyNoInteractions(maintenancePlanRepository, maintenanceReminderRepository);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "DUE_SOON, 12, 450, Prochain entretien dans 450 km ou 12 jours.",
            "DUE_SOON, 1, -, Prochain entretien dans 1 jour.",
            "DUE_SOON, -, 450, Prochain entretien dans 450 km.",
            "OVERDUE, -3, -200, Entretien dépassé de 200 km et 3 jours.",
            "OVERDUE, -1, 300, Entretien dépassé de 1 jour.",
            "OVERDUE, 40, -200, Entretien dépassé de 200 km."
    })
    void should_build_the_body(MaintenanceDueStatus status, Long days, Integer km, String expected) {
        assertThat(MaintenanceReminderService.buildBody(due(status, days, km))).isEqualTo(expected);
    }

    private void nextDue(Long lastMaintenanceId, MaintenanceDueStatus status) {
        when(maintenanceService.computeNextDue(plan))
                .thenReturn(new MaintenanceService.NextDue(lastMaintenanceId, due(status, 5L, null)));
    }

    private static BikeMaintenanceView.Due due(MaintenanceDueStatus status, Long days, Integer km) {
        return new BikeMaintenanceView.Due(status, null, null, days, km);
    }

    private void runAt(LocalTime time) {
        try (MockedStatic<LocalTime> clock = mockStatic(LocalTime.class, CALLS_REAL_METHODS)) {
            clock.when(() -> LocalTime.now(ZoneId.of("Europe/Paris"))).thenReturn(time);
            service.sendMaintenanceReminders();
        }
    }

}
