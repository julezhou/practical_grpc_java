package com.jule.practical.domain.vo;

import lombok.Data;

import java.util.List;

/**
 * 分页查询参数
 */
@Data
public class PageVo<T> {

    /**
     * 状态码
     */
    private Integer code;

    /**
     * 总条数
     */
    private Long total;

    /**
     * 消息
     */
    private String message;

    /**
     * 数据
     */
    private List<T> data;

    public static <T> PageVo<T> of(Long total, List<T> data) {
        PageVo<T> pageVo = new PageVo<>();
        pageVo.setTotal(total);
        pageVo.setData(data);
        return pageVo;
    }

    public static <T> PageVo<T> of() {
        PageVo<T> pageVo = new PageVo<>();
        return pageVo;
    }
}
