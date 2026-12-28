package com.xingong.activitymanage.activity.venue;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import com.xingong.activitymanage.common.annotation.RequiresPermission;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import static com.xingong.activitymanage.activity.venue.VenueModels.*;

@RestController
@RequestMapping("/api/venue")
public class VenueController {
    private final VenueCatalog catalog;
    private final VenueBookingService bookings;
    public VenueController(VenueCatalog catalog,VenueBookingService bookings) {
        this.catalog=catalog;
        this.bookings=bookings;
    }

    @GetMapping
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> catalog() { return Result.success(catalog.catalog()); }

    @PostMapping("/dictionary/{kind}")
    @RequiresRole(value="ADMIN",activityAdmin=true)
    public Result<?> dictionary(@PathVariable String kind,@RequestBody @Valid Dictionary value) {
        catalog.dictionary(kind,value);
        return Result.success();
    }

    @GetMapping("/resources")
    @RequiresPermission(value={"venue:create","venue:update","venue:disable","venue:block"},all=false)
    public Result<?> resources(){return Result.success(catalog.catalog());}

    @PostMapping("/room")
    @RequiresPermission(value={"venue:create","venue:update","venue:disable"},all=false)
    @RequiresRole(value={},activityAdmin=true)
    public Result<?> save(@RequestBody @Valid Room value) {
        catalog.save(value);
        return Result.success();
    }

    @DeleteMapping("/{kind}/{id}")
    @RequiresRole(value="ADMIN",activityAdmin=true)
    public Result<?> delete(@PathVariable String kind,@PathVariable Long id) {
        catalog.delete(kind,id);
        return Result.success();
    }

    public record Query(LocalDateTime start,LocalDateTime end,int setupMinutes,int cleanupMinutes,int count) {}
    @PostMapping("/availability")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> availability(@RequestBody Query q) {
        return Result.success(catalog.availability(Window.of(q.start,q.end,q.setupMinutes,q.cleanupMinutes),q.count));
    }

    @PostMapping("/block")
    @RequiresPermission("venue:block")
    @RequiresRole(value={},activityAdmin=true)
    public Result<?> block(@RequestBody @Valid Block b) {
        catalog.block(b);
        return Result.success();
    }

    @DeleteMapping("/block/{venue}/{id}")
    @RequiresPermission("venue:block")
    @RequiresRole(value={},activityAdmin=true)
    public Result<?> release(@PathVariable Long venue,@PathVariable Long id) {
        catalog.release(venue,id);
        return Result.success();
    }

    @GetMapping("/calendar")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> calendar(@RequestParam String start,@RequestParam String end) {
        return Result.success(bookings.calendar(LocalDate.parse(start),LocalDate.parse(end)));
    }

    @GetMapping("/history/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> history(@PathVariable Long id) { return Result.success(bookings.history(id)); }

    @PutMapping("/booking/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> change(@PathVariable Long id,@RequestBody @Valid Change c) {
        bookings.change(id,c);
        return Result.success();
    }
}
