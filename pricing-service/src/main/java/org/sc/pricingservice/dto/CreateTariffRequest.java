package org.sc.pricingservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@Schema(description = "Tariff components in minor currency units (non-negative). Currency ISO-like code up to 8 chars.")
public class CreateTariffRequest {
    @NotNull
    @Min(0)
    @Schema(description = "Base fee in minor units", example = "500")
    private Long baseFeeMinor;
    @NotNull
    @Min(0)
    @Schema(description = "Per kilometer in minor units", example = "50")
    private Long perKmFeeMinor;
    @NotNull
    @Min(0)
    @Schema(description = "Per kilogram in minor units", example = "30")
    private Long perKgFeeMinor;
    @Size(max = 8)
    @Schema(description = "Optional currency code", maxLength = 8, example = "USD")
    private String currency;
    @Schema(description = "When null, defaults to now (server time).")
    private OffsetDateTime effectiveFrom;
}
