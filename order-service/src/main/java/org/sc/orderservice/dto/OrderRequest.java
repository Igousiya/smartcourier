package org.sc.orderservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import org.sc.common.validation.IndianPincode;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Payload to create an order. Pickup/dropoff pincodes are valid 6-digit Indian PINs; weight must be positive; DB stores NUMERIC(6,2).")
public class OrderRequest {
    @NotBlank
    @Size(max = 4000)
    @Schema(description = "Pickup location text", maxLength = 4000, example = "221B Baker Street, London")
    private String pickupAddress;
    @NotBlank
    @Pattern(regexp = IndianPincode.REGEX, message = IndianPincode.MESSAGE)
    @Schema(description = "Pickup area Indian PIN — 6 digits, first digit 1–9", example = "560001")
    private String pickupPincode;
    @NotBlank
    @Size(max = 4000)
    @Schema(description = "Drop-off location text", maxLength = 4000, example = "10 Downing St, London")
    private String dropoffAddress;
    @NotBlank
    @Pattern(regexp = IndianPincode.REGEX, message = IndianPincode.MESSAGE)
    @Schema(description = "Drop-off area Indian PIN — 6 digits, first digit 1–9", example = "110009")
    private String dropoffPincode;
    @NotNull
    @DecimalMin(value = "0.01", inclusive = true)
    @Digits(integer = 4, fraction = 2)
    @Schema(description = "Weight in kilograms; max 9999.99", example = "12.5")
    private BigDecimal weightKg;
}
