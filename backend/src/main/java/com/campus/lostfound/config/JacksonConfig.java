package com.campus.lostfound.config;

import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Jackson 配置：统一 LocalDateTime / LocalDate 的 JSON 格式。
 * 序列化输出 "yyyy-MM-dd HH:mm:ss"，反序列化同时兼容 "yyyy-MM-dd HH:mm:ss" 与 ISO 格式。
 */
@Configuration
public class JacksonConfig {

    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule();
            module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME));
            module.addDeserializer(LocalDateTime.class, new FlexibleLocalDateTimeDeserializer());
            module.addDeserializer(LocalDate.class, new FlexibleLocalDateDeserializer());
            builder.modules(module);
        };
    }

    /** 兼容多种日期时间写法的反序列化器 */
    public static class FlexibleLocalDateTimeDeserializer extends StdDeserializer<LocalDateTime> {

        public FlexibleLocalDateTimeDeserializer() {
            super(LocalDateTime.class);
        }

        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            text = text.trim().replace('T', ' ');
            if (text.length() == 16) {
                text = text + ":00";
            }
            try {
                return LocalDateTime.parse(text, DATE_TIME);
            } catch (DateTimeParseException e) {
                throw new IOException("日期时间格式不正确，应为 yyyy-MM-dd HH:mm:ss，实际：" + text);
            }
        }
    }

    /** 兼容 "yyyy-MM-dd" 与 "yyyy-MM-dd HH:mm:ss" 的日期反序列化器 */
    public static class FlexibleLocalDateDeserializer extends StdDeserializer<LocalDate> {

        public FlexibleLocalDateDeserializer() {
            super(LocalDate.class);
        }

        @Override
        public LocalDate deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            text = text.trim();
            if (text.length() > 10) {
                text = text.substring(0, 10);
            }
            try {
                return LocalDate.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            } catch (DateTimeParseException e) {
                throw new IOException("日期格式不正确，应为 yyyy-MM-dd，实际：" + text);
            }
        }
    }
}
