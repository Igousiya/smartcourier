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
import org.sc.orderservice.validation.ValidPhone;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Payload to create an order. Pickup/dropoff pincodes are valid 6-digit Indian PINs; weight must be positive.")
public class OrderRequest {

    /**
     * Sender (pickup contact) name.
     * Must be 2–255 characters and contain only letters, spaces, hyphens, apostrophes, or periods.
     */
    @NotBlank(message = "Sender name is required")
    @Size(min = 2, max = 255, message = "Sender name must be between 2 and 255 characters")
    @Pattern(
            regexp = "^[\\p{L}\\p{M}'\\-. ]+$",
            message = "Sender name may only contain letters, spaces, hyphens, apostrophes, or periods"
    )
    @Schema(description = "Full name of the sender (pickup contact)", minLength = 2, maxLength = 255, example = "Ravi Kumar")
    private String senderName;

    /**
     * Sender contact phone.
     * Must contain 10–15 digits; may be formatted with +, spaces, hyphens, parentheses.
     */
    @NotBlank(message = "Sender phone number is required")
    @ValidPhone
    @Schema(description = "Sender contact phone number (exactly 12 digits, optional country code)", maxLength = 32, example = "+91 98765 43210")
    private String senderPhone;

    @NotBlank(message = "Pickup address is required")
    @Size(max = 4000, message = "Pickup address must not exceed 4000 characters")
    @Schema(description = "Pickup location text", maxLength = 4000, example = "BTM Layout, Bengaluru")
    private String pickupAddress;

    @NotBlank(message = "Pickup pincode is required")
    @Pattern(regexp = IndianPincode.REGEX, message = IndianPincode.MESSAGE)
    @Schema(description = "Pickup area Indian PIN — 6 digits, first digit 1–9", example = "560076")
    private String pickupPincode;

    /**
     * Receiver (delivery contact) name.
     * Must be 2–255 characters and contain only letters, spaces, hyphens, apostrophes, or periods.
     */
    @NotBlank(message = "Receiver name is required")
    @Size(min = 2, max = 255, message = "Receiver name must be between 2 and 255 characters")
    @Pattern(
            regexp = "^[\\p{L}\\p{M}'\\-. ]+$",
            message = "Receiver name may only contain letters, spaces, hyphens, apostrophes, or periods"
    )
    @Schema(description = "Full name of the receiver (delivery contact)", minLength = 2, maxLength = 255, example = "Priya Sharma")
    private String receiverName;

    /**
     * Receiver contact phone.
     * Must contain 10–15 digits; may be formatted with +, spaces, hyphens, parentheses.
     */
    @NotBlank(message = "Receiver phone number is required")
    @ValidPhone
    @Schema(description = "Receiver contact phone number (exactly 12 digits, optional country code)", maxLength = 32, example = "+91 98111 22333")
    private String receiverPhone;

    @NotBlank(message = "Drop-off address is required")
    @Size(max = 4000, message = "Drop-off address must not exceed 4000 characters")
    @Schema(description = "Drop-off location text", maxLength = 4000, example = "MG Road, Bengaluru")
    private String dropoffAddress;

    @NotBlank(message = "Drop-off pincode is required")
    @Pattern(regexp = IndianPincode.REGEX, message = IndianPincode.MESSAGE)
    @Schema(description = "Drop-off area Indian PIN — 6 digits, first digit 1–9", example = "560001")
    private String dropoffPincode;

    @NotNull(message = "Weight is required")
    @DecimalMin(value = "0.01", inclusive = true, message = "Weight must be at least 0.01 kg")
    @Digits(integer = 4, fraction = 2, message = "Weight must be a number with up to 4 integer and 2 decimal digits (max 9999.99 kg)")
    @Schema(description = "Weight in kilograms; max 9999.99", example = "2.5")
    private BigDecimal weightKg;
}
