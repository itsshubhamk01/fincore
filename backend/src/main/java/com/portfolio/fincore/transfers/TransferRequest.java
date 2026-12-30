package com.portfolio.fincore.transfers;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

record TransferRequest(
    @NotNull UUID sourceId,
    @NotNull UUID destinationId,
    @NotNull @Pattern(regexp = "[0-9]{1,17}([.][0-9]{1,2})?") String amount,
    @NotNull @Pattern(regexp = "INR") String currency
) {}
