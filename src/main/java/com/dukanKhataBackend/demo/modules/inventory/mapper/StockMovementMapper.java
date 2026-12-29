package com.dukanKhataBackend.demo.modules.inventory.mapper;

import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.StockMovementResponse;

import com.dukanKhataBackend.demo.modules.inventory.entity.StockMovement;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.util.Objects;
import java.util.function.Function;

@Component
public class StockMovementMapper {

    private static final int MONEY_SCALE = 2;

    private static final RoundingMode MONEY_ROUNDING =
            RoundingMode.HALF_UP;

    // Convert one stock movement into a response DTO

    public StockMovementResponse toResponse(

            StockMovement stockMovement,

            String itemName

    ) {

        Objects.requireNonNull(
                stockMovement,
                "Stock movement cannot be null"
        );

        Objects.requireNonNull(
                itemName,
                "Inventory item name cannot be null"
        );

        BigDecimal movementValue =
                calculateMovementValue(stockMovement);

        boolean stockIn =
                isStockIn(stockMovement);

        return new StockMovementResponse(

                stockMovement.getId(),

                stockMovement.getBusinessId(),

                stockMovement.getInventoryItemId(),

                itemName,

                stockMovement.getMovementType(),

                stockMovement.getBaseUnit(),

                stockMovement.getQuantity(),

                stockMovement.getQuantityBefore(),

                stockMovement.getQuantityAfter(),

                stockMovement.getUnitCost(),

                movementValue,

                stockIn,

                stockMovement.getReferenceType(),

                stockMovement.getReferenceId(),

                stockMovement.getReason(),

                stockMovement.getCreatedAt()
        );
    }

    // Calculate the monetary magnitude of a stock movement

    public BigDecimal calculateMovementValue(
            StockMovement stockMovement
    ) {

        if (stockMovement.getMovementAmount() != null) {
            return stockMovement.getMovementAmount();
        }
        return stockMovement.getQuantity()

                .abs()

                .multiply(
                        stockMovement.getUnitCost()
                )

                .setScale(
                        MONEY_SCALE,
                        MONEY_ROUNDING
                );
    }

    // Determine whether stock was added

    public boolean isStockIn(
            StockMovement stockMovement
    ) {

        return stockMovement.getQuantity()

                .compareTo(BigDecimal.ZERO) > 0;
    }

    // Convert paginated stock movement history

    public InventoryPageResponse<StockMovementResponse>
    toPageResponse(

            Page<StockMovement> movementPage,

            Function<StockMovement, StockMovementResponse>
                    responseMapper

    ) {

        Objects.requireNonNull(
                movementPage,
                "Stock movement page cannot be null"
        );

        Objects.requireNonNull(
                responseMapper,
                "Response mapper cannot be null"
        );

        Page<StockMovementResponse> responsePage =
                movementPage.map(responseMapper);

        return InventoryPageResponse.from(responsePage);
    }
}
