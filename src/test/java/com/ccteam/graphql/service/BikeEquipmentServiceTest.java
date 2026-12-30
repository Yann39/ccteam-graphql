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

import com.ccteam.graphql.entities.Bike;
import com.ccteam.graphql.entities.BikeEquipment;
import com.ccteam.graphql.enums.CurrencyCode;
import com.ccteam.graphql.repository.BikeEquipmentRepository;
import com.ccteam.graphql.repository.BikeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.bike;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BikeEquipmentServiceTest {

    private static final String OWNER = "jane@example.com";
    private static final String OTHER = "john@example.com";
    private static final long BIKE_ID = 10L;

    @Mock
    private BikeRepository bikeRepository;
    @Mock
    private BikeEquipmentRepository bikeEquipmentRepository;
    @InjectMocks
    private BikeEquipmentService service;

    private final Bike bike = bike(BIKE_ID, member(1L, OWNER));

    @BeforeEach
    void setUp() {
        lenient().when(bikeRepository.findById(BIKE_ID)).thenReturn(Optional.of(bike));
    }

    @Test
    void should_create_an_equipment_at_the_end_of_the_list() {
        // the positions may have holes after a deletion
        when(bikeEquipmentRepository.findByBikeIdOrderByPositionAscIdAsc(BIKE_ID))
                .thenReturn(List.of(equipment(1L, 0), equipment(2L, 4)));

        service.createBikeEquipment(BIKE_ID, "  Exhaust ", " ", 199.995, null, " Loud ", "2026-03-04T15:30:00", OWNER);

        final BikeEquipment saved = saved();
        assertThat(saved.getBike()).isSameAs(bike);
        assertThat(saved.getPosition()).isEqualTo(5);
        assertThat(saved.getDesignation()).isEqualTo("Exhaust");
        assertThat(saved.getReference()).isNull();
        assertThat(saved.getPrice()).isEqualTo("200.00");
        assertThat(saved.getCurrency()).isEqualTo(CurrencyCode.CHF);
        assertThat(saved.getComment()).isEqualTo("Loud");
        // only the day matters
        assertThat(saved.getPurchaseDate()).isEqualTo("2026-03-04T00:00:00");
    }

    @Test
    void the_first_equipment_is_at_position_zero() {
        service.createBikeEquipment(BIKE_ID, "Exhaust", null, null, CurrencyCode.EUR, null, null, OWNER);

        final BikeEquipment saved = saved();
        assertThat(saved.getPosition()).isZero();
        assertThat(saved.getPrice()).isNull();
        assertThat(saved.getCurrency()).isEqualTo(CurrencyCode.EUR);
    }

    @Test
    void should_refuse_an_invalid_equipment() {
        assertRefused("bike_equipment_designation_required", null, null, null, null, null);
        assertRefused("bike_equipment_designation_required", "  ", null, null, null, null);
        assertRefused("bike_equipment_designation_too_long", "a".repeat(129), null, null, null, null);
        assertRefused("bike_equipment_reference_too_long", "Exhaust", "a".repeat(65), null, null, null);
        assertRefused("bike_equipment_comment_too_long", "Exhaust", null, null, "a".repeat(501), null);
        assertRefused("price_invalid", "Exhaust", null, -0.01, null, null);
        assertRefused("bike_equipment_purchase_date_invalid", "Exhaust", null, null, null, "04.03.2026");
        verify(bikeEquipmentRepository, never()).save(any());
    }

    @Test
    void should_accept_the_maximum_lengths() {
        service.createBikeEquipment(BIKE_ID, "a".repeat(128), "b".repeat(64), 0d, null, "c".repeat(500), null, OWNER);

        assertThat(saved().getDesignation()).hasSize(128);
    }

    @Test
    void should_reorder_the_equipments() {
        final BikeEquipment first = equipment(1L, 0);
        final BikeEquipment second = equipment(2L, 1);
        final BikeEquipment third = equipment(3L, 2);
        final BikeEquipment fourth = equipment(4L, 3);
        when(bikeEquipmentRepository.findByBikeIdOrderByPositionAscIdAsc(BIKE_ID))
                .thenReturn(List.of(first, second, third, fourth));

        // unknown and repeated ids are ignored, the ones left out follow in their current order
        service.reorderBikeEquipments(BIKE_ID, List.of(4L, 999L, 2L, 4L), OWNER);

        assertThat(List.of(fourth, second, first, third)).extracting(BikeEquipment::getPosition)
                .containsExactly(0, 1, 2, 3);
    }

    @Test
    void should_refuse_the_bike_of_another_member() {
        when(bikeEquipmentRepository.findById(1L)).thenReturn(Optional.of(equipment(1L, 0)));
        final List<Long> ids = List.of(1L);

        assertErrorCode("bike_not_owned", () -> service.getBikeEquipments(BIKE_ID, OTHER));
        assertErrorCode("bike_not_owned",
                () -> service.createBikeEquipment(BIKE_ID, "Exhaust", null, null, null, null, null, OTHER));
        assertErrorCode("bike_not_owned",
                () -> service.updateBikeEquipment(1L, "Exhaust", null, null, null, null, null, OTHER));
        assertErrorCode("bike_not_owned", () -> service.deleteBikeEquipment(1L, OTHER));
        assertErrorCode("bike_not_owned", () -> service.reorderBikeEquipments(BIKE_ID, ids, OTHER));
        verify(bikeEquipmentRepository, never()).save(any());
        verify(bikeEquipmentRepository, never()).delete(any());
    }

    @Test
    void should_refuse_unknown_bike_and_equipment() {
        assertErrorCode("bike_not_found", () -> service.getBikeEquipments(404L, OWNER));
        assertErrorCode("bike_equipment_not_found", () -> service.deleteBikeEquipment(404L, OWNER));
    }

    private void assertRefused(String code, String designation, String reference, Double price, String comment,
                               String purchaseDate) {
        assertErrorCode(code, () -> service.createBikeEquipment(BIKE_ID, designation, reference, price, null, comment,
                purchaseDate, OWNER));
    }

    private BikeEquipment saved() {
        final ArgumentCaptor<BikeEquipment> captor = ArgumentCaptor.forClass(BikeEquipment.class);
        verify(bikeEquipmentRepository).save(captor.capture());
        return captor.getValue();
    }

    private BikeEquipment equipment(Long id, int position) {
        final BikeEquipment equipment = new BikeEquipment();
        equipment.setId(id);
        equipment.setBike(bike);
        equipment.setPosition(position);
        return equipment;
    }

}
