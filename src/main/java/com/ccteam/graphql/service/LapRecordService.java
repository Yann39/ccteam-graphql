/*
 * Copyright (c) 2024 by Yann39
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
import com.ccteam.graphql.config.graphql.CustomGraphQLException;
import com.ccteam.graphql.config.security.OwnershipGuard;
import com.ccteam.graphql.entities.Bike;
import com.ccteam.graphql.entities.LapRecord;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.entities.Track;
import com.ccteam.graphql.repository.BikeRepository;
import com.ccteam.graphql.repository.LapRecordRepository;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.repository.TrackRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * {@link LapRecord} service.
 *
 * @author yann39
 * @since 1.0.0
 */
@Service
@Slf4j
public class LapRecordService {

    private final LapRecordRepository lapRecordRepository;
    private final MemberRepository memberRepository;
    private final TrackRepository trackRepository;
    private final BikeRepository bikeRepository;

    public LapRecordService(LapRecordRepository lapRecordRepository, MemberRepository memberRepository, TrackRepository trackRepository, BikeRepository bikeRepository) {
        this.lapRecordRepository = lapRecordRepository;
        this.memberRepository = memberRepository;
        this.trackRepository = trackRepository;
        this.bikeRepository = bikeRepository;
    }

    /**
     * Get all public lap records.
     *
     * @return A list of {@link LapRecord} objects representing the members
     */
    public List<LapRecord> getAllLapRecords() {
        return lapRecordRepository.findAllCustom();
    }

    /**
     * Get the public lap records for the specified member. Private records are never returned here,
     * whoever the caller is (owner and admins included).
     *
     * @param memberId The ID of the member for which to retrieve the lap records
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    public List<LapRecord> getLapRecordsByMember(long memberId) {
        return lapRecordRepository.findPublicByMemberIdCustom(memberId);
    }

    /**
     * Get all lap records (public and private) owned by the member with the  specified email.
     * Only meant to be called with the email of the authenticated user, so members only ever see their own
     * private records.
     *
     * @param email The email of the authenticated member
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    public List<LapRecord> getOwnLapRecords(String email) {
        return lapRecordRepository.findByMemberEmailCustom(email);
    }

    /**
     * Get the public lap records for the specified track.
     *
     * @param trackId The ID of the track for which to retrieve the lap records
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    public List<LapRecord> getLapRecordsByTrack(long trackId) {
        return lapRecordRepository.findByTrackIdCustom(trackId);
    }

    /**
     * Create a new lap record.
     *
     * @param memberId   The member ID
     * @param trackId    The track ID
     * @param bikeId     The bike ID
     * @param recordDate The lap record date as ISO 8601 string
     * @param lapTime    The lap time in milliseconds
     * @param conditions The track conditions
     * @param comments   Some comment about the lap record
     * @param isPublic   Whether the lap record is visible to other members ({@code null} defaults to public)
     * @param authentication The current Spring Security authentication
     * @return A {@link LapRecord} object representing the lap record just created
     */
    public LapRecord createLapRecord(long memberId, long trackId, long bikeId, String recordDate, int lapTime, String conditions, String comments, Boolean isPublic, Authentication authentication) {

        final Optional<Member> memberOptional = memberRepository.findByIdCustom(memberId);
        if (memberOptional.isEmpty()) {
            log.error("Member with ID {} has not been found in the database", memberId);
            throw new CustomGraphQLException("member_not_found", "Specified member ID has not been found in the database");
        }

        OwnershipGuard.checkOwnerOrAdmin(memberOptional.get(), authentication);

        final Optional<Track> trackOptional = trackRepository.findByIdCustom(trackId);
        if (trackOptional.isEmpty()) {
            log.error("Track with ID {} has not been found in the database", trackId);
            throw new CustomGraphQLException("track_not_found", "Specified track ID has not been found in the database");
        }

        final Optional<Bike> bikeOptional = bikeRepository.findById(bikeId);
        if (bikeOptional.isEmpty()) {
            log.error("Bike with ID {} has not been found in the database", bikeId);
            throw new CustomGraphQLException("bike_not_found", "Specified bike ID has not been found in the database");
        }

        checkBikeOwner(bikeOptional.get(), memberOptional.get(), authentication);

        final LapRecord lapRecord = new LapRecord();
        lapRecord.setMember(memberOptional.get());
        lapRecord.setTrack(trackOptional.get());
        lapRecord.setBike(bikeOptional.get());
        lapRecord.setRecordDate(LocalDateTime.parse(recordDate));
        lapRecord.setLapTime(lapTime);
        lapRecord.setConditions(conditions);
        lapRecord.setComments(comments);
        lapRecord.setIsPublic(isPublic == null || isPublic);
        lapRecord.setCreatedOn(DateTimeUtils.nowUtc());

        return lapRecordRepository.save(lapRecord);
    }

    /**
     * Update the lap record represented by the given lap record ID with the specified data.
     *
     * @param lapRecordId The lap record ID
     * @param trackId     The track ID
     * @param bikeId      The bike ID
     * @param recordDate  The lap record date as ISO 8601 string
     * @param lapTime     The lap time in milliseconds
     * @param conditions  The track conditions
     * @param comments    Some comment about the lap record
     * @param isPublic    Whether the lap record is visible to other members ({@code null} keeps the current visibility)
     * @param authentication The current Spring Security authentication
     * @return A {@link LapRecord} object representing the lap record just created
     */
    public LapRecord updateLapRecord(long lapRecordId, long trackId, long bikeId, String recordDate, int lapTime, String conditions, String comments, Boolean isPublic, Authentication authentication) {

        final Optional<LapRecord> lapRecordOptional = lapRecordRepository.findByIdCustom(lapRecordId);
        if (lapRecordOptional.isEmpty()) {
            log.error("Lap record with id {} not found in the database", lapRecordId);
            throw new CustomGraphQLException("lap_record_not_found", "Specified lap record ID has not been found in the database");
        }

        final LapRecord lapRecord = lapRecordOptional.get();
        OwnershipGuard.checkOwnerOrAdmin(lapRecord.getMember(), authentication);

        final Optional<Track> trackOptional = trackRepository.findByIdCustom(trackId);
        if (trackOptional.isEmpty()) {
            log.error("Track with ID {} has not been found in the database", trackId);
            throw new CustomGraphQLException("track_not_found", "Specified track ID has not been found in the database");
        }

        final Optional<Bike> bikeOptional = bikeRepository.findById(bikeId);
        if (bikeOptional.isEmpty()) {
            log.error("Bike with ID {} has not been found in the database", bikeId);
            throw new CustomGraphQLException("bike_not_found", "Specified bike ID has not been found in the database");
        }

        // the bike already set on the lap record can be kept, whoever owns it
        if (lapRecord.getBike() == null || !lapRecord.getBike().getId().equals(bikeId)) {
            checkBikeOwner(bikeOptional.get(), lapRecord.getMember(), authentication);
        }

        lapRecord.setTrack(trackOptional.get());
        lapRecord.setBike(bikeOptional.get());
        lapRecord.setRecordDate(LocalDateTime.parse(recordDate));
        lapRecord.setLapTime(lapTime);
        lapRecord.setConditions(conditions);
        lapRecord.setComments(comments);
        if (isPublic != null) {
            lapRecord.setIsPublic(isPublic);
        }
        lapRecord.setModifiedOn(DateTimeUtils.nowUtc());

        return lapRecordRepository.save(lapRecord);
    }

    /**
     * Delete the lap record represented by the given lap record ID.
     *
     * @param lapRecordId The ID of the {@link LapRecord} to delete
     * @param authentication The current Spring Security authentication
     * @return A {@link LapRecord} object representing the lap record just deleted
     */
    public LapRecord deleteLapRecord(long lapRecordId, Authentication authentication) {
        final Optional<LapRecord> lapRecordOptional = lapRecordRepository.findByIdCustom(lapRecordId);
        if (lapRecordOptional.isEmpty()) {
            log.error("Lap record with id {} not found in the database", lapRecordId);
            throw new CustomGraphQLException("lap_record_not_found", "Specified lap record ID has not been found in the database");
        }

        final LapRecord lapRecord = lapRecordOptional.get();
        OwnershipGuard.checkOwnerOrAdmin(lapRecord.getMember(), authentication);

        lapRecordRepository.delete(lapRecord);
        return lapRecord;
    }

    /**
     * Check that the bike of a lap record belongs to the member who recorded the lap. Admins are not restricted.
     * <p>
     * Only the IDs are compared, as the owner of the bike is lazily loaded.
     */
    private static void checkBikeOwner(Bike bike, Member member, Authentication authentication) {
        if (OwnershipGuard.isAdmin(authentication)) {
            return;
        }
        if (bike.getMember() == null || !bike.getMember().getId().equals(member.getId())) {
            log.warn("Bike {} does not belong to member {}, lap record refused", bike.getId(), member.getId());
            throw new CustomGraphQLException("forbidden", "The bike does not belong to the member of the lap record");
        }
    }

}
