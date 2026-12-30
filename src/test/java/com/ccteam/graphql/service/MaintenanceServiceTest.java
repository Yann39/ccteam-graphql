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

import com.ccteam.graphql.config.DateTimeUtils;
import com.ccteam.graphql.entities.Bike;
import com.ccteam.graphql.entities.Maintenance;
import com.ccteam.graphql.entities.MaintenanceOperation;
import com.ccteam.graphql.entities.MaintenancePlan;
import com.ccteam.graphql.enums.CurrencyCode;
import com.ccteam.graphql.enums.MaintenanceDueStatus;
import com.ccteam.graphql.enums.MaintenanceOperationType;
import com.ccteam.graphql.model.BikeMaintenanceView;
import com.ccteam.graphql.model.MaintenanceOperationInput;
import com.ccteam.graphql.repository.BikeRepository;
import com.ccteam.graphql.repository.MaintenancePlanRepository;
import com.ccteam.graphql.repository.MaintenanceReminderRepository;
import com.ccteam.graphql.repository.MaintenanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.bike;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaintenanceServiceTest {

    private static final String OWNER = "jane@example.com";
    private static final long BIKE_ID = 10L;
    private static final String DATE = "2026-05-01T00:00:00";
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);
    private static final List<MaintenanceOperationInput> OIL =
            List.of(new MaintenanceOperationInput(MaintenanceOperationType.ENGINE_OIL, null, null, null));

    @Mock
    private BikeRepository bikeRepository;
    @Mock
    private MaintenancePlanRepository maintenancePlanRepository;
    @Mock
    private MaintenanceRepository maintenanceRepository;
    @Mock
    private MaintenanceReminderRepository maintenanceReminderRepository;
    @InjectMocks
    private MaintenanceService service;

    private Bike bike;

    @BeforeEach
    void setUp() {
        bike = bike(BIKE_ID, member(1L, OWNER));
        lenient().when(bikeRepository.findById(BIKE_ID)).thenReturn(Optional.of(bike));
    }

    // ---- next maintenance due ----

    @ParameterizedTest
    @CsvSource({
            "2026-06-14, -1, OVERDUE",
            "2026-06-15, 0, DUE_SOON",
            "2026-07-15, 30, DUE_SOON",
            "2026-07-16, 31, OK"
    })
    void due_date_status(LocalDate dueDate, long remainingDays, MaintenanceDueStatus status) {
        final Maintenance last = maintenance(dueDate.minusYears(1).atStartOfDay(), null);

        final BikeMaintenanceView.Due due = dueToday(plan(null, 12), last, null);

        assertThat(due).isEqualTo(new BikeMaintenanceView.Due(status, dueDate.atStartOfDay(), null, remainingDays, null));
    }

    @ParameterizedTest
    @CsvSource({
            "15001, -1, OVERDUE",
            "15000, 0, OVERDUE",
            "14999, 1, DUE_SOON",
            "14500, 500, DUE_SOON",
            "14499, 501, OK"
    })
    void due_mileage_status(int odometerKm, int remainingKm, MaintenanceDueStatus status) {
        final Maintenance last = maintenance(LocalDateTime.parse(DATE), 10_000);

        final BikeMaintenanceView.Due due = dueToday(plan(5_000, null), last, odometerKm);

        assertThat(due).isEqualTo(new BikeMaintenanceView.Due(status, null, 15_000, null, remainingKm));
    }

    @Test
    void whichever_comes_first_decides() {
        // recent, but ridden more than the interval
        final Maintenance recent = maintenance(LocalDateTime.parse(DATE), 10_000);
        assertThat(dueToday(plan(5_000, 12), recent, 16_000).status()).isEqualTo(MaintenanceDueStatus.OVERDUE);

        // barely ridden, but too old
        final Maintenance old = maintenance(LocalDateTime.parse("2024-05-01T00:00:00"), 10_000);
        assertThat(dueToday(plan(5_000, 12), old, 10_100).status()).isEqualTo(MaintenanceDueStatus.OVERDUE);
    }

    @Test
    void due_is_unknown_without_enough_data() {
        final Maintenance withoutOdometer = maintenance(LocalDateTime.parse(DATE), null);

        assertThat(dueToday(null, withoutOdometer, 1).status()).isEqualTo(MaintenanceDueStatus.UNKNOWN);
        assertThat(dueToday(plan(5_000, 12), null, 1).status()).isEqualTo(MaintenanceDueStatus.UNKNOWN);
        assertThat(dueToday(plan(5_000, null), withoutOdometer, 1).status()).isEqualTo(MaintenanceDueStatus.UNKNOWN);
    }

    @Test
    void view_counts_from_the_last_maintenance_that_resets_the_plan() {
        final Maintenance tire = maintenance(LocalDateTime.parse("2026-06-01T00:00:00"), 14_000);
        tire.setResetsPlan(false);
        final Maintenance service1 = maintenance(LocalDateTime.parse(DATE), 10_000);
        when(maintenanceRepository.findByBikeIdWithOperations(BIKE_ID)).thenReturn(List.of(tire, service1));
        when(maintenancePlanRepository.findByBikeId(BIKE_ID)).thenReturn(Optional.of(plan(5_000, null)));

        final BikeMaintenanceView view = service.getBikeMaintenance(BIKE_ID, OWNER);

        assertThat(view.maintenances()).hasSize(2);
        assertThat(view.nextDue().dueKm()).isEqualTo(15_000);
    }

    @Test
    void view_sums_the_prices_per_currency() {
        final Maintenance maintenance = maintenance(LocalDateTime.parse(DATE), null);
        maintenance.getOperations().addAll(List.of(
                operation("10.50", CurrencyCode.CHF), operation("4.50", CurrencyCode.CHF),
                operation(null, CurrencyCode.CHF), operation("7.00", CurrencyCode.EUR)));
        when(maintenanceRepository.findByBikeIdWithOperations(BIKE_ID)).thenReturn(List.of(maintenance));

        assertThat(service.getBikeMaintenance(BIKE_ID, OWNER).maintenances().getFirst().totals())
                .containsExactlyInAnyOrder(
                        new BikeMaintenanceView.Amount(CurrencyCode.CHF, new BigDecimal("15.00")),
                        new BikeMaintenanceView.Amount(CurrencyCode.EUR, new BigDecimal("7.00")));
    }

    // ---- ownership ----

    @Test
    void should_refuse_the_bike_of_another_member() {
        final String other = "john@example.com";

        assertErrorCode("bike_not_owned", () -> service.getBikeMaintenance(BIKE_ID, other));
        assertErrorCode("bike_not_owned", () -> service.setMaintenancePlan(BIKE_ID, 5_000, 12, other));
        assertErrorCode("bike_not_owned", () -> service.deleteMaintenancePlan(BIKE_ID, other));
        assertErrorCode("bike_not_owned",
                () -> service.createMaintenance(BIKE_ID, DATE, null, null, null, OIL, other));
        assertErrorCode("bike_not_owned", () -> service.updateBikeOdometer(BIKE_ID, 1, other));
    }

    @Test
    void should_refuse_the_maintenance_of_another_member() {
        when(maintenanceRepository.findById(5L)).thenReturn(Optional.of(maintenance(LocalDateTime.parse(DATE), null)));

        assertErrorCode("bike_not_owned", () -> service.deleteMaintenance(5L, "john@example.com"));
        assertErrorCode("bike_not_owned",
                () -> service.updateMaintenance(5L, DATE, null, null, null, OIL, "john@example.com"));
        verify(maintenanceRepository, never()).delete(any());
    }

    @Test
    void owner_email_is_case_insensitive() {
        assertThat(service.getBikeMaintenance(BIKE_ID, "JANE@example.com").bikeId()).isEqualTo(BIKE_ID);
    }

    @Test
    void should_refuse_unknown_bike_and_maintenance() {
        assertErrorCode("bike_not_found", () -> service.getBikeMaintenance(404L, OWNER));
        assertErrorCode("maintenance_not_found", () -> service.deleteMaintenance(404L, OWNER));
    }

    // ---- plan ----

    @Test
    void should_refuse_an_empty_or_non_positive_plan() {
        assertErrorCode("maintenance_plan_empty", () -> service.setMaintenancePlan(BIKE_ID, null, null, OWNER));
        assertErrorCode("maintenance_plan_invalid", () -> service.setMaintenancePlan(BIKE_ID, 0, null, OWNER));
        assertErrorCode("maintenance_plan_invalid", () -> service.setMaintenancePlan(BIKE_ID, 5_000, -1, OWNER));
        verify(maintenancePlanRepository, never()).save(any());
    }

    @Test
    void changing_the_plan_replaces_it_and_resets_the_reminders() {
        final MaintenancePlan existing = plan(5_000, 12);
        existing.setId(3L);
        when(maintenancePlanRepository.findByBikeId(BIKE_ID)).thenReturn(Optional.of(existing));

        final BikeMaintenanceView view = service.setMaintenancePlan(BIKE_ID, 6_000, null, OWNER);

        verify(maintenancePlanRepository).save(existing);
        verify(maintenanceReminderRepository).deleteByBikeId(BIKE_ID);
        assertThat(view.plan()).isEqualTo(new BikeMaintenanceView.Plan(3L, 6_000, null));
        assertThat(existing.getModifiedOn()).isNotNull();
    }

    // ---- maintenances ----

    @Test
    void should_create_a_maintenance_with_its_defaults() {
        service.createMaintenance(BIKE_ID, DATE, 12_000, null, "   ", List.of(
                new MaintenanceOperationInput(MaintenanceOperationType.ENGINE_OIL, " ", 10.005, null),
                new MaintenanceOperationInput(MaintenanceOperationType.OTHER, " Polish ", null, CurrencyCode.EUR)), OWNER);

        final Maintenance saved = savedMaintenance();
        assertThat(saved.getBike()).isSameAs(bike);
        assertThat(saved.getMaintenanceDate()).isEqualTo(DATE);
        assertThat(saved.getResetsPlan()).isTrue();
        assertThat(saved.getComment()).isNull();
        assertThat(saved.getOperations()).extracting(MaintenanceOperation::getPosition).containsExactly(0, 1);
        final MaintenanceOperation oil = saved.getOperations().getFirst();
        assertThat(oil.getLabel()).isNull();
        assertThat(oil.getPrice()).isEqualTo("10.01");
        assertThat(oil.getCurrency()).isEqualTo(CurrencyCode.CHF);
        final MaintenanceOperation other = saved.getOperations().getLast();
        assertThat(other.getLabel()).isEqualTo("Polish");
        assertThat(other.getPrice()).isNull();
        assertThat(other.getCurrency()).isEqualTo(CurrencyCode.EUR);
    }

    @Test
    void should_refuse_an_invalid_maintenance() {
        final List<MaintenanceOperationInput> otherWithoutLabel =
                List.of(new MaintenanceOperationInput(MaintenanceOperationType.OTHER, " ", null, null));

        assertErrorCode("maintenance_no_operation",
                () -> service.createMaintenance(BIKE_ID, DATE, null, null, null, List.of(), OWNER));
        assertErrorCode("maintenance_no_operation",
                () -> service.createMaintenance(BIKE_ID, DATE, null, null, null, null, OWNER));
        assertErrorCode("odometer_invalid",
                () -> service.createMaintenance(BIKE_ID, DATE, -1, null, null, OIL, OWNER));
        assertErrorCode("maintenance_operation_label_required",
                () -> service.createMaintenance(BIKE_ID, DATE, null, null, null, otherWithoutLabel, OWNER));
        verify(maintenanceRepository, never()).save(any());
    }

    @Test
    void a_higher_reading_moves_the_odometer_forward() {
        bike.setOdometerKm(10_000);

        service.createMaintenance(BIKE_ID, DATE, 12_000, null, null, OIL, OWNER);

        assertThat(bike.getOdometerKm()).isEqualTo(12_000);
        assertThat(bike.getOdometerUpdatedOn()).isEqualTo(DATE);
        verify(bikeRepository).save(bike);
    }

    @Test
    void an_old_reading_never_moves_the_odometer_backwards() {
        bike.setOdometerKm(10_000);

        service.createMaintenance(BIKE_ID, DATE, 8_000, null, null, OIL, OWNER);

        assertThat(bike.getOdometerKm()).isEqualTo(10_000);
        verify(bikeRepository, never()).save(any());
    }

    @Test
    void updating_a_maintenance_replaces_its_operations_and_resets_the_reminders() {
        final Maintenance existing = maintenance(LocalDateTime.parse(DATE), null);
        existing.getOperations().add(operation("5.00", CurrencyCode.CHF));
        when(maintenanceRepository.findById(5L)).thenReturn(Optional.of(existing));

        service.updateMaintenance(5L, DATE, null, false, " done ", OIL, OWNER);

        assertThat(existing.getOperations()).singleElement()
                .extracting(MaintenanceOperation::getType).isEqualTo(MaintenanceOperationType.ENGINE_OIL);
        assertThat(existing.getResetsPlan()).isFalse();
        assertThat(existing.getComment()).isEqualTo("done");
        verify(maintenanceReminderRepository).deleteByBikeId(BIKE_ID);
    }

    @Test
    void deleting_a_maintenance_resets_the_reminders() {
        final Maintenance existing = maintenance(LocalDateTime.parse(DATE), null);
        when(maintenanceRepository.findById(5L)).thenReturn(Optional.of(existing));

        service.deleteMaintenance(5L, OWNER);

        verify(maintenanceRepository).delete(existing);
        verify(maintenanceReminderRepository).deleteByBikeId(BIKE_ID);
    }

    // ---- odometer ----

    @Test
    void the_odometer_can_be_corrected_downwards() {
        bike.setOdometerKm(10_000);

        assertThat(service.updateBikeOdometer(BIKE_ID, 9_000, OWNER).odometerKm()).isEqualTo(9_000);
        verify(bikeRepository).save(bike);
    }

    @Test
    void should_refuse_an_invalid_odometer() {
        assertErrorCode("odometer_invalid", () -> service.updateBikeOdometer(BIKE_ID, null, OWNER));
        assertErrorCode("odometer_invalid", () -> service.updateBikeOdometer(BIKE_ID, -1, OWNER));
    }

    private BikeMaintenanceView.Due dueToday(MaintenancePlan plan, Maintenance last, Integer odometerKm) {
        try (MockedStatic<DateTimeUtils> clock = mockStatic(DateTimeUtils.class, CALLS_REAL_METHODS)) {
            clock.when(DateTimeUtils::todayParis).thenReturn(TODAY);
            return service.computeNextDue(plan, last, odometerKm);
        }
    }

    private Maintenance savedMaintenance() {
        final ArgumentCaptor<Maintenance> captor = ArgumentCaptor.forClass(Maintenance.class);
        verify(maintenanceRepository).save(captor.capture());
        return captor.getValue();
    }

    private Maintenance maintenance(LocalDateTime date, Integer odometerKm) {
        final Maintenance maintenance = new Maintenance();
        maintenance.setBike(bike);
        maintenance.setMaintenanceDate(date);
        maintenance.setOdometerKm(odometerKm);
        return maintenance;
    }

    private static MaintenanceOperation operation(String price, CurrencyCode currency) {
        final MaintenanceOperation operation = new MaintenanceOperation();
        operation.setType(MaintenanceOperationType.BATTERY);
        operation.setPrice(price != null ? new BigDecimal(price) : null);
        operation.setCurrency(currency);
        return operation;
    }

    private static MaintenancePlan plan(Integer intervalKm, Integer intervalMonths) {
        final MaintenancePlan plan = new MaintenancePlan();
        plan.setIntervalKm(intervalKm);
        plan.setIntervalMonths(intervalMonths);
        return plan;
    }

}
