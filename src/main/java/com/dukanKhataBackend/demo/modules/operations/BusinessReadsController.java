package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.response.ApiResponse;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}")
public class BusinessReadsController {
    private final BusinessReads reads;
    public BusinessReadsController(BusinessReads reads) { this.reads = reads; }

    @GetMapping("/customers/summary")
    public ApiResponse<ReadWindow.Page<BusinessReads.Customer>> customers(@PathVariable long businessId,
            @RequestParam(required=false) Long before, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success("Success", reads.customers(businessId,before,size));
    }

    @GetMapping("/customers/{customerId}/history")
    public ApiResponse<ReadWindow.Page<BusinessReads.Transaction>> history(@PathVariable long businessId,
            @PathVariable long customerId, @RequestParam(required=false) Long before,
            @RequestParam(defaultValue="20") int size) {
        return ApiResponse.success("Success", reads.history(businessId,customerId,before,size));
    }

    @GetMapping("/dashboard/summary")
    public ApiResponse<BusinessReads.Dashboard> dashboard(@PathVariable long businessId,
            @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to) {
        return ApiResponse.success("Success", reads.dashboard(businessId,from,to));
    }
}
