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

package com.ccteam.graphql.controller.graphql;

import com.ccteam.graphql.entities.LapRecord;
import com.ccteam.graphql.service.LapRecordService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.util.List;

/**
 * {@link LapRecord} GraphQL controller.
 *
 * @author yann39
 * @since 1.0.0
 */
@Controller
@Slf4j
public class LapRecordController {

    private final LapRecordService lapRecordService;

    public LapRecordController(LapRecordService lapRecordService) {
        this.lapRecordService = lapRecordService;
    }

    /**
     * Get all lap records.
     *
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    @PreAuthorize("hasRole('GUEST')")
    @QueryMapping
    public List<LapRecord> getAllLapRecords() {
        log.info("Received call to getAllLapRecords");
        return lapRecordService.getAllLapRecords();
    }

    /**
     * Get the public lap records for the specified member given its ID.
     * Private records are never returned here, even when the member asks
     * about themselves, they are only visible through {@link #getMyLapRecords}.
     *
     * @param memberId The ID of the member for which to retrieve lap records
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    @PreAuthorize("hasRole('GUEST')")
    @QueryMapping
    public List<LapRecord> getMemberLapRecords(@Argument Long memberId) {
        log.info("Received call to getMemberLapRecords with parameters memberId = {}", memberId);
        return lapRecordService.getLapRecordsByMember(memberId);
    }

    /**
     * Get all lap records (public and private) of the authenticated member.
     *
     * @param authentication The current Spring Security authentication
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    @PreAuthorize("hasRole('GUEST')")
    @QueryMapping
    public List<LapRecord> getMyLapRecords(Authentication authentication) {
        log.info("Received call to getMyLapRecords for user {}", authentication.getName());
        return lapRecordService.getOwnLapRecords(authentication.getName());
    }

    /**
     * Get all lap records for the specified track given its ID.
     *
     * @param trackId The ID of the track for which to retrieve lap records
     * @return A list of {@link LapRecord} objects representing the lap records
     */
    @PreAuthorize("hasRole('GUEST')")
    @QueryMapping
    public List<LapRecord> getTrackLapRecords(@Argument Long trackId) {
        log.info("Received call to getTrackLapRecords with parameters trackId = {}", trackId);
        return lapRecordService.getLapRecordsByTrack(trackId);
    }

    /**
     * Create a new lap record.
     *
     * @param memberId   The member ID
     * @param trackId    The track ID
     * @param recordDate The lap record date as ISO 8601 string
     * @param lapTime    The lap time in milliseconds
     * @param conditions The track conditions
     * @param comments   Some comment about the lap record
     * @param isPublic   Whether the lap record is visible to other members ({@code null} defaults to public)
     * @param authentication The current Spring Security authentication
     * @return A {@link LapRecord} object representing the lap record just created
     */
    @PreAuthorize("hasRole('MEMBER')")
    @MutationMapping
    public LapRecord createLapRecord(@Argument long memberId,
                                     @Argument long trackId,
                                     @Argument long bikeId,
                                     @Argument String recordDate,
                                     @Argument int lapTime,
                                     @Argument String conditions,
                                     @Argument String comments,
                                     @Argument Boolean isPublic,
                                     Authentication authentication) {
        log.info("Received call to createLapRecord with parameters memberId = {}, trackId = {}, bikeId = {}, recordDate = {}, lapTime = {}, conditions = {}, comments = {}, isPublic = {}",
                memberId, trackId, bikeId, recordDate, lapTime, conditions, comments, isPublic);
        return lapRecordService.createLapRecord(memberId, trackId, bikeId, recordDate, lapTime, conditions,
                comments, isPublic, authentication);
    }

    /**
     * Update the lap record represented by the given lap record ID with the specified data.
     *
     * @param lapRecordId The lap record ID
     * @param trackId     The track ID
     * @param recordDate  The lap record date as ISO 8601 string
     * @param lapTime     The lap time in milliseconds
     * @param conditions  The track conditions
     * @param comments    Some comment about the lap record
     * @param isPublic    Whether the lap record is visible to other members ({@code null} keeps the current visibility)
     * @param authentication The current Spring Security authentication
     * @return A {@link LapRecord} object representing the lap record just created
     */
    @PreAuthorize("hasRole('MEMBER')")
    @MutationMapping
    public LapRecord updateLapRecord(@Argument long lapRecordId,
                                     @Argument long trackId,
                                     @Argument long bikeId,
                                     @Argument String recordDate,
                                     @Argument int lapTime,
                                     @Argument String conditions,
                                     @Argument String comments,
                                     @Argument Boolean isPublic,
                                     Authentication authentication) {
        log.info("Received call to updateLapRecord with parameters lapRecordId = {}, trackId = {}, bikeId = {}, recordDate = {}, lapTime = {}, conditions = {}, comments = {}, isPublic = {}",
                lapRecordId, trackId, bikeId, recordDate, lapTime, conditions, comments, isPublic);
        return lapRecordService.updateLapRecord(lapRecordId, trackId, bikeId, recordDate, lapTime, conditions,
                comments, isPublic, authentication);
    }

    /**
     * Delete the lap record represented by the given lap record ID.
     *
     * @param lapRecordId The ID of the {@link LapRecord} to delete
     * @param authentication The current Spring Security authentication
     * @return A {@link LapRecord} object representing the lap record just deleted
     */
    @PreAuthorize("hasRole('MEMBER')")
    @MutationMapping
    public LapRecord deleteLapRecord(@Argument long lapRecordId, Authentication authentication) {
        log.info("Received call to deleteLapRecord with parameters lapRecordId = {}", lapRecordId);
        return lapRecordService.deleteLapRecord(lapRecordId, authentication);
    }

}