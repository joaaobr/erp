package com.comercialhub.report;

import com.comercialhub.report.dto.InventoryReportResponse;
import com.comercialhub.report.dto.SalesReportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Relatórios", description = "Relatórios de vendas, produtos, clientes, estoque e indicadores financeiros")
@SecurityRequirement(name = "bearerAuth")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/sales")
    @Operation(summary = "Relatório de vendas do período",
            description = "Resultados por produto, cliente, forma de pagamento e dia, além de indicadores financeiros.")
    public SalesReportResponse salesReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return reportService.salesReport(from, to);
    }

    @GetMapping("/inventory")
    @Operation(summary = "Posição e movimentações do estoque no período")
    public InventoryReportResponse inventoryReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return reportService.inventoryReport(from, to);
    }
}
