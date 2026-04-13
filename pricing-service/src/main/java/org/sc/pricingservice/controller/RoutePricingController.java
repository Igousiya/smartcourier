package org.sc.pricingservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.sc.common.validation.IndianPincode;
import org.sc.pricingservice.dto.RoutePricingResponse;
import org.sc.pricingservice.service.RoutePricingCalculationService;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/pricing")
@RequiredArgsConstructor
@Validated
@Tag(
        name = "Public route pricing",
        description = "Unauthenticated quote by PIN pair and weight. Idempotent for identical parameters within cache TTL.")
public class RoutePricingController {

    private final RoutePricingCalculationService routePricingCalculationService;

    @GetMapping(value = "/calculate", produces = MediaType.APPLICATION_JSON_VALUE)
    @SecurityRequirements
    @Operation(
            summary = "Calculate route price (public)",
            description =
                    """
                            Returns estimated distance (Haversine on synthetic coordinates, or MOCK mode) and total in \
                            minor currency units using **base fare**, **per-kilometre**, **per-kilogram**, and optional \
                            **surge** when advanced pricing is enabled. Results are cached in Redis per \
                            source/destination/weight for a configurable TTL. Rate limited per client IP (default \
                            10 requests/minute). Same query parameters yield the same quote until the cache entry \
                            expires (idempotent).""")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Quote computed or served from cache",
                content =
                        @Content(
                                mediaType = MediaType.APPLICATION_JSON_VALUE,
                                schema = @Schema(implementation = RoutePricingResponse.class),
                                examples =
                                        @ExampleObject(
                                                name = "sample",
                                                value =
                                                        """
                                                                {
                                                                  "sourcePincode": "560001",
                                                                  "destinationPincode": "110009",
                                                                  "weightKg": 12.5,
                                                                  "distanceKm": 1742.5,
                                                                  "distanceMode": "HAVERSINE",
                                                                  "distanceChargeMinor": 2098000,
                                                                  "weightChargeMinor": 10000,
                                                                  "totalMinor": 2108000,
                                                                  "currency": "INR",
                                                                  "surgeApplied": false,
                                                                  "surgeMultiplierEffective": 1.0,
                                                                  "servedFromCache": false,
                                                                  "distanceFallbackUsed": false
                                                                }"""))),
        @ApiResponse(responseCode = "400", description = "Missing or invalid PIN or weight parameters"),
        @ApiResponse(responseCode = "429", description = "Too many requests from this IP")
    })
    public RoutePricingResponse calculate(
            @Parameter(description = "Origin Indian PIN (6 digits, first 1–9)", example = "560001")
                    @RequestParam("sourcePincode")
                    @NotBlank(message = IndianPincode.MESSAGE)
                    @Pattern(regexp = IndianPincode.REGEX, message = IndianPincode.MESSAGE)
                    String sourcePincode,
            @Parameter(description = "Destination Indian PIN (6 digits, first 1–9)", example = "110009")
                    @RequestParam("destinationPincode")
                    @NotBlank(message = IndianPincode.MESSAGE)
                    @Pattern(regexp = IndianPincode.REGEX, message = IndianPincode.MESSAGE)
                    String destinationPincode,
            @Parameter(description = "Shipment weight in kilograms (positive; max 9999.99)", example = "12.5")
                    @RequestParam("weightKg")
                    @NotNull(message = "weightKg is required")
                    @DecimalMin(value = "0.01", inclusive = true, message = "weightKg must be at least 0.01")
                    @Digits(integer = 4, fraction = 2, message = "weightKg: at most 4 integer digits and 2 fraction digits")
                    BigDecimal weightKg) {
        return routePricingCalculationService.calculate(sourcePincode, destinationPincode, weightKg);
    }
}
