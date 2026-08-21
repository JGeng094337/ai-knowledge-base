package org.example.aiknowledgebase.common;

import lombok.Data;

@Data
public class Result<T> {        //使用<T>泛型，可以接收任何类型的data数据，创建时返回Knowledgebase，列表查询时返回Page<Knowledgebase>，删除时返回null
    private int code;       // 状态码：200成功，其他失败
    private String message;     // 提示信息
    private T data;     // 实际数据

    // 成功：有数据
    public static <T> Result<T> success(T data){
        Result<T> r = new Result<>();
        r.code = 200;
        r.message = "success";
        r.data = data;
        return r;
    }

    // 成功：无数据（比如删除接口）
    public static <T> Result<T> success(){
        return success(null);
    }

    // 失败：自定义错误码和消息
    public static <T> Result<T> error(int code,String message){
        Result<T> r = new Result<>();
        r.code = code;
        r.message = message;
        return r;
    }
}
