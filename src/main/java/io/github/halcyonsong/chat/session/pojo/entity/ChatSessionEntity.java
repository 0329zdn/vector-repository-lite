package io.github.halcyonsong.chat.session.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("chat_session")
public class ChatSessionEntity {

    @TableId(value = "session_id", type = IdType.INPUT)
    private String sessionId;

    private String title;

    private Integer summaryCursor;

    private Long createTime;

    private Long updateTime;
}
