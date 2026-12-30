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

import com.ccteam.graphql.entities.LikedNews;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.entities.News;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.repository.NewsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NewsServiceTest {

    private static final String DATE = "2026-07-13T10:00:00";

    @Mock
    private NewsRepository newsRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private PushNotificationService pushNotificationService;
    @InjectMocks
    private NewsService service;

    private final Member jane = member(1L, "jane@example.com");
    private final News news = new News();

    @BeforeEach
    void setUp() {
        news.setId(5L);
        news.setLikedNews(new HashSet<>());
        lenient().when(newsRepository.findByIdCustom(5L)).thenReturn(Optional.of(news));
        lenient().when(memberRepository.findByIdCustom(1L)).thenReturn(Optional.of(jane));
        lenient().when(memberRepository.existsById(1L)).thenReturn(true);
    }

    @Test
    void creating_a_news_notifies_the_members() {
        when(newsRepository.save(any())).thenReturn(news);

        // the notification is a best effort, its failure (false by default here) must not matter
        assertThat(service.createNews("Title", "Catch", "Content", DATE, 1L)).isSameAs(news);

        final ArgumentCaptor<News> captor = ArgumentCaptor.forClass(News.class);
        verify(newsRepository).save(captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("Title");
        assertThat(captor.getValue().getNewsDate()).isEqualTo(DATE);
        assertThat(captor.getValue().getCreatedBy()).isSameAs(jane);
        verify(pushNotificationService).sendToTopic("news", "Nouvelle actualité", "Title",
                Map.of("type", "news", "id", "5"));
    }

    @Test
    void updating_a_news_does_not_notify_again() {
        when(newsRepository.save(news)).thenReturn(news);

        service.updateNews(5L, "New title", "Catch", "Content", DATE, 1L);

        assertThat(news.getTitle()).isEqualTo("New title");
        assertThat(news.getModifiedBy()).isSameAs(jane);
        verifyNoInteractions(pushNotificationService);
    }

    @Test
    void should_like_a_news_only_once() {
        service.likeNews(5L, 1L);
        verify(newsRepository).likeNews(eq(1L), eq(5L), any());

        liked();
        assertErrorCode("news_already_liked_by_member", () -> service.likeNews(5L, 1L));
    }

    @Test
    void should_unlike_only_a_liked_news() {
        assertErrorCode("news_not_liked_by_member", () -> service.unlikeNews(5L, 1L));
        verify(newsRepository, never()).unlikeNews(anyLong(), anyLong());

        liked();
        service.unlikeNews(5L, 1L);
        verify(newsRepository).unlikeNews(1L, 5L);
    }

    @Test
    void should_refuse_unknown_news_and_member() {
        assertErrorCode("news_not_found", () -> service.getNewsById(404L));
        assertErrorCode("news_not_found", () -> service.updateNews(404L, "T", "C", "C", DATE, 1L));
        assertErrorCode("news_not_found", () -> service.deleteNews(404L));
        assertErrorCode("news_not_found", () -> service.likeNews(404L, 1L));
        assertErrorCode("news_not_found", () -> service.unlikeNews(404L, 1L));
        assertErrorCode("member_not_found", () -> service.createNews("T", "C", "C", DATE, 404L));
        assertErrorCode("member_not_found", () -> service.updateNews(5L, "T", "C", "C", DATE, 404L));
        assertErrorCode("member_not_found", () -> service.likeNews(5L, 404L));
        assertErrorCode("member_not_found", () -> service.unlikeNews(5L, 404L));
        verifyNoInteractions(pushNotificationService);
    }

    @Test
    void should_apply_the_requested_page_and_sort() {
        final Page<News> page = new PageImpl<>(List.of(news));
        when(newsRepository.findFilteredCustom(any(), any())).thenReturn(page);

        assertThat(service.getNewsFilteredPaginated("bike", 2, 10, "newsDate", "ASC")).containsExactly(news);
        service.getNewsFilteredPaginated("bike", 0, 5, "title", "desc");

        final ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(newsRepository, times(2)).findFilteredCustom(any(), captor.capture());
        assertThat(captor.getAllValues()).containsExactly(
                PageRequest.of(2, 10, Sort.by("newsDate").ascending()),
                PageRequest.of(0, 5, Sort.by("title").descending()));
    }

    private void liked() {
        final LikedNews like = new LikedNews();
        like.setNews(news);
        like.setMember(jane);
        news.getLikedNews().add(like);
    }

}
