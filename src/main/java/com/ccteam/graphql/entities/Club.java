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

package com.ccteam.graphql.entities;

import com.ccteam.graphql.config.DateTimeUtils;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * The club itself, as presented on the club page of the application: its description and its founding year.
 * <p>
 * The table holds a single row, created by the first update. The name and the logo of the club are part of the
 * application, and the board is given by the {@link Member#getBoardRole() board role} of the members.
 *
 * @author yann39
 * @since 1.4.0
 */
@Getter
@Setter
@Entity
@Table(name = "club")
public class Club {

    /**
     * Database identifier (primary key) of the club.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Description of the club (its history, its spirit...), plain text possibly on several lines, maximum 5000
     * characters.
     */
    @Column(length = 5000)
    private String description;

    /**
     * Year the club was founded (optional).
     */
    @Column
    private Integer foundedYear;

    /**
     * Address of the website of the club (optional), an http or https link of maximum 2048 characters.
     */
    @Column(length = 2048)
    private String website;

    /**
     * Timestamp when the club row was created.
     */
    @Column(nullable = false)
    private LocalDateTime createdOn = DateTimeUtils.nowUtc();

    /**
     * Timestamp when the club was last modified.
     */
    @Column
    private LocalDateTime modifiedOn;

}
