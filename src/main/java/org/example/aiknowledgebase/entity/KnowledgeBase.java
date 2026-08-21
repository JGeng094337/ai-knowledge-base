package org.example.aiknowledgebase.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data       //自动生成getter/setter/toString/equals方法
@TableName("knowledge_base")        //映射数据库表
public class KnowledgeBase {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String description;
    private Long userId;
    @TableLogic     //MyBatis-Plus的逻辑删除注解
    @TableField("is_delete")
    private Integer isDeleted;
    @TableField(fill = FieldFill.INSERT)        //插入时自动填充:执行INSERT操作时自动填充值（通常为当前时间）
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)     //插入和更新时自动填充：在INSERT和UPDATE操作时都会自动填充值（通常为当前时间）
    private LocalDateTime updateTime;
}
