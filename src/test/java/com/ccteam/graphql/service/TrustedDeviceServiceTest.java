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

import com.ccteam.graphql.entities.TrustedDevice;
import com.ccteam.graphql.model.TrustedDeviceView;
import com.ccteam.graphql.repository.TrustedDeviceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrustedDeviceServiceTest {

    private static final long MEMBER_ID = 1L;
    private static final String SECRET = "abc";
    /**
     * SHA-256 of {@link #SECRET} (FIPS 180-2 test vector).
     */
    private static final String HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    @Mock
    private TrustedDeviceRepository repository;
    @InjectMocks
    private TrustedDeviceService service;

    @Test
    void should_recognize_a_trusted_device_by_the_hash_of_its_secret() {
        when(repository.findByMemberIdAndTokenHash(MEMBER_ID, HASH)).thenReturn(Optional.of(device(5L, MEMBER_ID, HASH)));

        assertThat(service.isTrusted(MEMBER_ID, SECRET)).isTrue();
    }

    @Test
    void should_not_trust_an_unknown_device() {
        assertThat(service.isTrusted(MEMBER_ID, SECRET)).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void should_never_trust_a_blank_secret(String secret) {
        assertThat(service.isTrusted(MEMBER_ID, secret)).isFalse();
        service.trustDevice(MEMBER_ID, secret, "Phone");
        service.touch(MEMBER_ID, secret);

        verifyNoInteractions(repository);
    }

    @Test
    void should_store_the_hash_of_a_new_device_not_its_secret() {
        service.trustDevice(MEMBER_ID, SECRET, "Phone");

        final ArgumentCaptor<TrustedDevice> captor = ArgumentCaptor.forClass(TrustedDevice.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(captor.getValue().getTokenHash()).isEqualTo(HASH);
        assertThat(captor.getValue().getLabel()).isEqualTo("Phone");
        assertThat(captor.getValue().getLastUsedOn()).isNotNull();
    }

    @Test
    void trusting_a_known_device_only_refreshes_it() {
        final TrustedDevice known = device(5L, MEMBER_ID, HASH);
        known.setLabel("Phone");
        when(repository.findByMemberIdAndTokenHash(MEMBER_ID, HASH)).thenReturn(Optional.of(known));

        service.trustDevice(MEMBER_ID, SECRET, "Other label");

        verify(repository).save(known);
        assertThat(known.getLabel()).isEqualTo("Phone");
        assertThat(known.getLastUsedOn()).isNotNull();
    }

    @Test
    void list_flags_the_current_device() {
        when(repository.findByMemberIdOrderByLastUsedOnDesc(MEMBER_ID))
                .thenReturn(List.of(device(5L, MEMBER_ID, HASH), device(6L, MEMBER_ID, "other")));

        assertThat(service.listForMember(MEMBER_ID, SECRET)).extracting(TrustedDeviceView::current)
                .containsExactly(true, false);
        assertThat(service.listForMember(MEMBER_ID, null)).extracting(TrustedDeviceView::current)
                .containsExactly(false, false);
    }

    @Test
    void should_revoke_an_owned_device() {
        final TrustedDevice device = device(5L, MEMBER_ID, HASH);
        when(repository.findById(5L)).thenReturn(Optional.of(device));

        assertThat(service.revoke(MEMBER_ID, 5L)).isTrue();
        verify(repository).delete(device);
    }

    @Test
    void should_refuse_to_revoke_the_device_of_another_member() {
        when(repository.findById(5L)).thenReturn(Optional.of(device(5L, 2L, HASH)));

        assertThat(service.revoke(MEMBER_ID, 5L)).isFalse();
        assertThat(service.revoke(MEMBER_ID, 404L)).isFalse();
        verify(repository, never()).delete(any());
    }

    private static TrustedDevice device(Long id, Long memberId, String hash) {
        final TrustedDevice device = new TrustedDevice();
        device.setId(id);
        device.setMemberId(memberId);
        device.setTokenHash(hash);
        return device;
    }

}
