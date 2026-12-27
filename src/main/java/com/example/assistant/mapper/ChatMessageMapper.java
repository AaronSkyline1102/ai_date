package com.example.assistant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.assistant.dto.ChatSessionSummary;
import com.example.assistant.entity.ChatMessageEntity;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ChatMessageMapper extends BaseMapper<ChatMessageEntity> {

    /**
     * 从已有消息表聚合摘要。仅统计页面可见消息，工具日志不占聊天条数。
     * 先聚合再按首条用户消息的主键关联，避免每个会话再次扫描全部正文。
     * SQL 不依赖窗口函数，同时兼容 H2 (MySQL mode) 和 MySQL。
     */
    @Select("""
            SELECT summary.session_id,
                   LEFT(first_message.content, 160) AS title,
                   summary.message_count,
                   summary.updated_at
            FROM (
                SELECT session_id,
                       MIN(CASE WHEN role = 'user' THEN id END) AS first_user_id,
                       COUNT(*) AS message_count,
                       MAX(created_at) AS updated_at,
                       MAX(id) AS last_message_id
                FROM t_chat_message
                WHERE role IN ('user', 'assistant')
                GROUP BY session_id
            ) summary
            LEFT JOIN t_chat_message first_message ON first_message.id = summary.first_user_id
            ORDER BY summary.updated_at DESC, summary.last_message_id DESC
            """)
    List<ChatSessionSummary> selectSessionSummaries();
}
