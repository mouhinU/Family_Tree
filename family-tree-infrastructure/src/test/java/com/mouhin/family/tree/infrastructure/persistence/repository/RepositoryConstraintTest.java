package com.mouhin.family.tree.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyNodeDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.FamilyRelationDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.ForumReplyDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.ForumTopicDO;
import com.mouhin.family.tree.infrastructure.persistence.entity.NotificationDO;
import com.mouhin.family.tree.infrastructure.persistence.mapper.FamilyNodeMapper;
import com.mouhin.family.tree.infrastructure.persistence.mapper.FamilyRelationMapper;
import com.mouhin.family.tree.infrastructure.persistence.mapper.ForumReplyMapper;
import com.mouhin.family.tree.infrastructure.persistence.mapper.ForumTopicMapper;
import com.mouhin.family.tree.infrastructure.persistence.mapper.NotificationMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 仓储约束与并发更新单元测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@ExtendWith(MockitoExtension.class)
class RepositoryConstraintTest {

    @Mock
    private FamilyNodeMapper familyNodeMapper;
    @Mock
    private FamilyRelationMapper familyRelationMapper;
    @Mock
    private NotificationMapper notificationMapper;
    @Mock
    private ForumTopicMapper forumTopicMapper;
    @Mock
    private ForumReplyMapper forumReplyMapper;

    @BeforeAll
    static void installLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, FamilyNodeDO.class);
        TableInfoHelper.initTableInfo(assistant, FamilyRelationDO.class);
        TableInfoHelper.initTableInfo(assistant, NotificationDO.class);
        TableInfoHelper.initTableInfo(assistant, ForumTopicDO.class);
        TableInfoHelper.initTableInfo(assistant, ForumReplyDO.class);
    }

    @Test
    void batchUpdateGeneration_countsOnlySuccessfulVersionedUpdates() {
        FamilyNode stale = node(1L, 0, 2);
        FamilyNode current = node(2L, 4, 3);
        FamilyNode missingVersion = node(3L, null, 4);
        when(familyNodeMapper.update(any(), any())).thenReturn(0, 1);
        FamilyNodeRepositoryImpl repository = new FamilyNodeRepositoryImpl(familyNodeMapper);

        int updated = repository.batchUpdateGeneration(List.of(stale, current, missingVersion));

        assertEquals(1, updated);
        assertEquals(Integer.valueOf(0), stale.getVersion());
        assertEquals(Integer.valueOf(5), current.getVersion());
        assertNull(missingVersion.getVersion());
        verify(familyNodeMapper, times(2)).update(any(), any());
    }

    @Test
    void notificationMarkAsRead_scopesUpdateByNotificationAndOwner() {
        NotificationRepositoryImpl repository = new NotificationRepositoryImpl(notificationMapper);

        repository.markAsRead(10L, 20L);

        ArgumentCaptor<LambdaUpdateWrapper<NotificationDO>> captor = updateWrapperCaptor();
        verify(notificationMapper).update(isNull(), captor.capture());
        LambdaUpdateWrapper<NotificationDO> wrapper = captor.getValue();
        String whereSql = wrapper.getSqlSegment();
        assertTrue(whereSql.contains("id"));
        assertTrue(whereSql.contains("user_id"));
        assertTrue(wrapper.getSqlSet().contains("is_read"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(10L));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(20L));
    }

    @Test
    void forumImageReference_checksTopicsThenRepliesWithinFamily() {
        when(forumTopicMapper.selectCount(any())).thenReturn(0L);
        when(forumReplyMapper.selectCount(any())).thenReturn(1L);
        ForumRepositoryImpl repository = new ForumRepositoryImpl(forumTopicMapper, forumReplyMapper);
        Long familyId = 30L;
        String imageUrl = "/photos/family/example.jpg";

        boolean exists = repository.existsImageReference(familyId, imageUrl);

        assertTrue(exists);
        ArgumentCaptor<LambdaQueryWrapper<ForumTopicDO>> topicCaptor = topicWrapperCaptor();
        ArgumentCaptor<LambdaQueryWrapper<ForumReplyDO>> replyCaptor = replyWrapperCaptor();
        verify(forumTopicMapper).selectCount(topicCaptor.capture());
        verify(forumReplyMapper).selectCount(replyCaptor.capture());
        assertFamilyAndImageScope(topicCaptor.getValue().getSqlSegment(),
                topicCaptor.getValue().getParamNameValuePairs().values(), familyId, imageUrl);
        assertFamilyAndImageScope(replyCaptor.getValue().getSqlSegment(),
                replyCaptor.getValue().getParamNameValuePairs().values(), familyId, imageUrl);
    }

    @Test
    void relationUpdate_keepsStaleVersionWhenMapperReportsConflict() {
        FamilyRelation relation = new FamilyRelation();
        relation.setId(40L);
        relation.setVersion(3);
        when(familyRelationMapper.updateById(org.mockito.ArgumentMatchers.<FamilyRelationDO>any())).thenReturn(0);
        FamilyRelationRepositoryImpl repository = new FamilyRelationRepositoryImpl(familyRelationMapper);

        int updated = repository.update(relation);

        assertEquals(0, updated);
        assertEquals(Integer.valueOf(3), relation.getVersion());
    }

    private FamilyNode node(Long id, Integer version, int generation) {
        FamilyNode node = new FamilyNode();
        node.setId(id);
        node.setVersion(version);
        node.setGeneration(generation);
        return node;
    }

    private void assertFamilyAndImageScope(String sql, Iterable<?> parameters, Long familyId, String imageUrl) {
        assertTrue(sql.contains("family_id"));
        assertTrue(sql.contains("LOCATE"));
        boolean hasFamilyId = false;
        boolean hasImageUrl = false;
        for (Object parameter : parameters) {
            hasFamilyId |= familyId.equals(parameter);
            hasImageUrl |= imageUrl.equals(parameter);
        }
        assertTrue(hasFamilyId);
        assertTrue(hasImageUrl);
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<LambdaUpdateWrapper<NotificationDO>> updateWrapperCaptor() {
        return (ArgumentCaptor<LambdaUpdateWrapper<NotificationDO>>) (ArgumentCaptor<?>)
                ArgumentCaptor.forClass(Object.class);
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<LambdaQueryWrapper<ForumTopicDO>> topicWrapperCaptor() {
        return (ArgumentCaptor<LambdaQueryWrapper<ForumTopicDO>>) (ArgumentCaptor<?>)
                ArgumentCaptor.forClass(Object.class);
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<LambdaQueryWrapper<ForumReplyDO>> replyWrapperCaptor() {
        return (ArgumentCaptor<LambdaQueryWrapper<ForumReplyDO>>) (ArgumentCaptor<?>)
                ArgumentCaptor.forClass(Object.class);
    }
}
