package com.xingong.activitymanage.framework.config;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import java.time.*;
import java.util.Set;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.format.DateTimeFormatter;

/** 计划时间按分钟读写，审计与系统事件仍保留秒。兼容秒级历史快照。 */
@Configuration
public class JacksonConfig {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Set<String> PLANNED = Set.of("start","end","setup","cleanup","deadline",
            "startTime","endTime","signupStartTime","signupEndTime","preparationStart","preparationEnd",
            "completionTime","estimatedStartTime","estimatedEndTime","setupStartTime","cleanupEndTime",
            "start_time","end_time","signup_start_time","signup_end_time","setup_start_time","cleanup_end_time",
            "estimated_start_time","estimated_end_time","preparation_start_time","preparation_end_time","completion_time");

    private static boolean planned(String name) { return name!=null && PLANNED.contains(name); }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLocalDateTimeCustomizer() {
        return builder -> {
            builder.serializers(new StdSerializer<LocalDateTime>(LocalDateTime.class) {
                public void serialize(LocalDateTime value,JsonGenerator gen,SerializerProvider provider) throws IOException {
                    gen.writeString(value.format(planned(gen.getOutputContext().getCurrentName()) ? MINUTE : DATE_TIME_FORMATTER));
                }
            },new StdSerializer<LocalTime>(LocalTime.class) {
                public void serialize(LocalTime value,JsonGenerator gen,SerializerProvider provider) throws IOException {
                    String name=gen.getOutputContext().getCurrentName();
                    gen.writeString(("openingTime".equals(name)||"closingTime".equals(name))
                            ? value.withSecond(0).withNano(0).toString() : value.format(DateTimeFormatter.ISO_LOCAL_TIME));
                }
            });
            builder.deserializers(new StdDeserializer<LocalDateTime>(LocalDateTime.class) {
                public LocalDateTime deserialize(JsonParser parser,DeserializationContext ctx) throws IOException {
                    String raw=parser.getValueAsString();
                    if (raw==null) return (LocalDateTime)ctx.handleUnexpectedToken(LocalDateTime.class,parser);
                    if (raw.isBlank()) return null;
                    try {
                        var time=LocalDateTime.parse(raw.trim().replace(' ','T'));
                        return planned(parser.currentName()) ? time.withSecond(0).withNano(0) : time;
                    } catch (java.time.format.DateTimeParseException e) {
                        throw ctx.weirdStringException(raw,LocalDateTime.class,"请输入有效日期时间");
                    }
                }
            });
        };
    }
}
