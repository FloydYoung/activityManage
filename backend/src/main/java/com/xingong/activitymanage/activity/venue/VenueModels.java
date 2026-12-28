package com.xingong.activitymanage.activity.venue;

import jakarta.validation.constraints.*;
import java.time.*;

public final class VenueModels {
    private VenueModels() {}

    public record Dictionary(Long id,@NotBlank @Size(max=64) String code,@NotBlank @Size(max=100) String name,
                             @Size(max=200) String address,@Size(max=500) String description,
                             @Min(0) @Max(1) int status,int sortOrder) {}

    public record Room(Long id,@NotNull Long campusId,@NotNull Long typeId,
                       @NotBlank @Size(max=64) String code,@NotBlank @Size(max=100) String name,
                       @Size(max=100) String building,@Size(max=32) String floor,@Positive int capacity,
                       @NotBlank @Size(max=200) String address,@Size(max=500) String facilities,
                       @Size(max=500) String description,@NotNull LocalTime openingTime,@NotNull LocalTime closingTime,
                       @NotNull @Pattern(regexp="ENABLED|DISABLED|MAINTENANCE") String status) {
        public Room {
            if(openingTime!=null) openingTime=openingTime.withSecond(0).withNano(0);
            if(closingTime!=null) closingTime=closingTime.withSecond(0).withNano(0);
        }
    }

    public record Need(@NotNull Long venueId,@NotNull Long campusId,@Min(0) @Max(10080) int setupMinutes,
                       @Min(0) @Max(10080) int cleanupMinutes,@Size(max=500) String note) {}

    public record Block(@NotNull Long venueId,@NotNull LocalDateTime start,@NotNull LocalDateTime end,
                        @NotNull @Pattern(regexp="MAINTENANCE|CLOSED|SCHOOL|OTHER") String type,
                        @NotBlank @Size(max=500) String reason) {}

    public record Change(@Positive int revision,@NotNull @Pattern(regexp="ADJUST|CANCEL|COMPLETE") String operation,
                         Long venueId,LocalDateTime start,LocalDateTime end,
                         @Min(0) @Max(10080) int setupMinutes,@Min(0) @Max(10080) int cleanupMinutes,
                         @NotBlank @Size(max=500) String reason) {}

    public record Window(LocalDateTime start,LocalDateTime end,LocalDateTime setup,LocalDateTime cleanup) {
        public Window {
            start=minute(start); end=minute(end); setup=minute(setup); cleanup=minute(cleanup);
        }
        private static LocalDateTime minute(LocalDateTime t) {
            return t==null ? null : t.withSecond(0).withNano(0);
        }
        static Window of(LocalDateTime start,LocalDateTime end,int before,int after) {
            start=minute(start); end=minute(end);
            if(start==null || end==null || !start.isBefore(end)
                    || before<0 || after<0 || before>10080 || after>10080)
                throw new com.xingong.activitymanage.common.exception.BusinessException("请核对使用时间及布置、撤场分钟数");
            return new Window(start,end,start.minusMinutes(before),end.plusMinutes(after));
        }

        // 开关时间相同表示全天开放，关闭早于开放表示跨午夜营业。
        boolean within(LocalTime open,LocalTime close) {
            if(open.equals(close)) return true;
            LocalDate day=setup.toLocalDate();
            if(setup.toLocalTime().isBefore(open)) day=day.minusDays(1);
            LocalDateTime limit=day.atTime(close);
            if(close.isBefore(open)) limit=limit.plusDays(1);
            return !cleanup.isAfter(limit);
        }
    }

    record Booking(long id,long venue,long app,Long activity,long org,long creator,int count,int revision,
                   String status,Window window) {}
}
