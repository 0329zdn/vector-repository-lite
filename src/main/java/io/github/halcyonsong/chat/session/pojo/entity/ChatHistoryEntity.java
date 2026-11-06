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
@TableName("chat_history")
public class ChatHistoryEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String sessionId;

    private String role;

    private String content;

    private String status;

    private Long createTime;
}
