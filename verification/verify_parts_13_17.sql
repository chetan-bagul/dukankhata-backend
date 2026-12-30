-- Run ONLY on a development database after V15. Rolls back all fixture data.
BEGIN;
DO $$
DECLARE
    owner_id BIGINT;
    b BIGINT;
    other_b BIGINT;
    prod BIGINT;
    ing BIGINT;
    inv BIGINT;
    cat BIGINT;
    p BIGINT;
    e BIGINT;
    movement BIGINT;
    recipe BIGINT;
    batch BIGINT;

    price NUMERIC;
    q NUMERIC;
    count_rows BIGINT;
BEGIN
    INSERT INTO dukan_khata.users (
        name, email, password_hash
    ) VALUES (
        'Verification owner', 'verify-'||gen_random_uuid()||'@example.invalid', 'disabled'
    )
    RETURNING id INTO owner_id;
    INSERT INTO dukan_khata.businesses (
        owner_id, name, business_type
    ) VALUES (
        owner_id, 'Verification shop', 'Retail'
    )
    RETURNING id INTO b;
    INSERT INTO dukan_khata.businesses (
        owner_id, name, business_type
    ) VALUES (
        owner_id, 'Other verification shop', 'Retail'
    )
    RETURNING id INTO other_b;
    INSERT INTO dukan_khata.products (
        business_id, name, tracking_type, selling_unit, selling_price
    ) VALUES (
        b, 'Water bottle', 'QUANTITY_BASED', 'piece', 10
    )
    RETURNING id INTO prod;
    INSERT INTO dukan_khata.inventory_items (
        business_id, item_type, product_id, base_unit, current_quantity, average_unit_cost
    ) VALUES (
        b, 'PRODUCT', prod, 'PIECE', 20, 6.25
    )
    RETURNING id INTO inv;
    INSERT INTO dukan_khata.stock_movements (
        business_id, inventory_item_id, movement_type, base_unit, quantity, quantity_before,
        quantity_after, unit_cost
    ) VALUES (
        b, inv, 'PURCHASE', 'PIECE', 20, 0, 20, 6.25
    )
    RETURNING id INTO movement;
    -- V15 provisions the default categories when the fixture shop is inserted.
    SELECT id INTO STRICT cat FROM dukan_khata.expense_categories
    WHERE business_id=b AND code='INVENTORY_PURCHASE';
    INSERT INTO dukan_khata.purchases (
        business_id, purchase_date, total_paise, request_id, created_by
    ) VALUES (
        b, current_date, 12500, gen_random_uuid(), owner_id
    )
    RETURNING id INTO p;
    INSERT INTO dukan_khata.purchase_items (
        business_id, purchase_id, item_type, product_id, item_name, entered_quantity, entered_unit,
        base_unit, base_quantity, line_total_paise, unit_cost, tracked, inventory_item_id,
        stock_movement_id, average_cost_before, average_cost_after
    ) VALUES (
        b, p, 'PRODUCT', prod, 'Bottle', 20, 'PIECE', 'PIECE', 20, 12500, 6.25, true, inv, movement,
        0, 6.25
    );
    INSERT INTO dukan_khata.expenses (
        business_id, expense_date, name, source_type, category_id, category_type, amount_paise,
        request_id, created_by, purchase_id
    ) VALUES (
        b, current_date, 'Bottle purchase', 'PURCHASE', cat, 'INVENTORY_PURCHASE', 12500,
        gen_random_uuid(), owner_id, p
    )
    RETURNING id INTO e;
    INSERT INTO dukan_khata.expense_payments (
        business_id, expense_id, amount_paise, payment_method, payment_date, request_id, created_by
    ) VALUES (
        b, e, 5000, 'CASH', current_date, gen_random_uuid(), owner_id
    );
    IF (SELECT amount_paise FROM dukan_khata.expenses WHERE id=e) - (SELECT sum(amount_paise) FROM dukan_khata.expense_payments WHERE expense_id=e) <> 7500 THEN
        RAISE EXCEPTION 'incorrect outstanding';
    END IF;
    BEGIN
        INSERT INTO dukan_khata.expenses (
            business_id, expense_date, name, source_type, category_id, category_type, amount_paise,
            request_id, created_by, purchase_id
        ) VALUES (
            b, current_date, 'Duplicate', 'PURCHASE', cat, 'INVENTORY_PURCHASE', 12500,
            gen_random_uuid(), owner_id, p
        );
        RAISE EXCEPTION 'duplicate unexpectedly accepted';
    EXCEPTION
        WHEN unique_violation THEN
            NULL;
    END;
    BEGIN
        UPDATE dukan_khata.inventory_items SET current_quantity=-1 WHERE id=inv;
        RAISE EXCEPTION 'negative inventory unexpectedly accepted';
    EXCEPTION
        WHEN check_violation THEN
            NULL;
    END;
    BEGIN
        INSERT INTO dukan_khata.expense_payments (
            business_id, expense_id, amount_paise, payment_method, payment_date, request_id,
            created_by
        ) VALUES (
            other_b, e, 100, 'CASH', current_date, gen_random_uuid(), owner_id
        );
        RAISE EXCEPTION 'cross business unexpectedly accepted';
    EXCEPTION
        WHEN foreign_key_violation THEN
            NULL;
    END;
    UPDATE dukan_khata.inventory_items SET current_quantity=50,average_unit_cost=(20*6.25+210)/50 WHERE id=inv RETURNING current_quantity,average_unit_cost INTO q,price;
    IF q<>50 OR price<>6.70 THEN
        RAISE EXCEPTION 'weighted average';
    END IF;
    BEGIN
        INSERT INTO dukan_khata.purchases (
            business_id, purchase_date, total_paise, request_id, created_by
        ) VALUES (
            b, current_date, 21000, gen_random_uuid(), owner_id
        );
        RAISE EXCEPTION 'simulated transaction failure' USING ERRCODE='P0002';
    EXCEPTION
        WHEN SQLSTATE 'P0002' THEN
            NULL;
    END;
    SELECT count(*) INTO count_rows FROM dukan_khata.purchases WHERE business_id=b;
    IF count_rows<>1 THEN
        RAISE EXCEPTION 'rollback failed';
    END IF;

    -- Record a production batch with a known ingredient cost.
    INSERT INTO dukan_khata.products (
        business_id, name, tracking_type, selling_unit, selling_price, inventory_policy
    ) VALUES (
        b, 'Tea', 'BATCH_BASED', 'cup', 12, 'RECIPE_BASED'
    )
    RETURNING id INTO prod;
    INSERT INTO dukan_khata.ingredients (
        business_id, name, base_unit, inventory_tracking_enabled
    ) VALUES (
        b, 'Milk', 'ML', true
    )
    RETURNING id INTO ing;
    INSERT INTO dukan_khata.inventory_items (
        business_id, item_type, ingredient_id, base_unit, current_quantity, average_unit_cost
    ) VALUES (
        b, 'INGREDIENT', ing, 'ML', 6000, 0.08233333
    )
    RETURNING id INTO inv;
    -- Use the existing fixed-serving recipe mode.
    INSERT INTO dukan_khata.product_recipes (
        business_id, product_id, batch_unit, output_mode, servings_per_batch
    ) VALUES (
        b, prod, 'jar', 'FIXED_YIELD', 80
    )
    RETURNING id INTO recipe;
    INSERT INTO dukan_khata.production_batches (
        business_id, product_id, recipe_id, recipe_version, product_name, batch_unit,
        production_date, batch_count, servings_per_batch, estimated_servings, selling_price_paise,
        estimated_revenue_paise, known_cost_paise, total_cost_paise, cost_per_serving,
        estimated_profit_paise, request_id, created_by
    ) VALUES (
        b, prod, recipe, 1, 'Tea', 'jar', current_date, 1, 80, 80, 1200, 96000, 24700, 24700,
        3.0875, 71300, gen_random_uuid(), owner_id
    )
    RETURNING id INTO batch;
    INSERT INTO dukan_khata.stock_movements (
        business_id, inventory_item_id, movement_type, base_unit, quantity, quantity_before,
        quantity_after, unit_cost
    ) VALUES (
        b, inv, 'PRODUCTION_CONSUMPTION', 'ML', -3000, 6000, 3000, 0.08233333
    )
    RETURNING id INTO movement;
    INSERT INTO dukan_khata.production_batch_ingredients (
        business_id, batch_id, ingredient_id, ingredient_name, base_unit, consumed_quantity,
        tracked, unit_cost_snapshot, consumption_cost_paise, inventory_item_id, stock_movement_id
    ) VALUES (
        b, batch, ing, 'Milk', 'ML', 3000, true, 0.08233333, 24700, inv, movement
    );
    UPDATE dukan_khata.inventory_items SET current_quantity=3000 WHERE id=inv;
    IF (SELECT estimated_profit_paise FROM dukan_khata.production_batches WHERE id=batch)<>71300 THEN
        RAISE EXCEPTION 'production profit';
    END IF;
    BEGIN
        UPDATE dukan_khata.production_batches SET estimated_profit_paise=999 WHERE id=batch;
        RAISE EXCEPTION 'bad profit unexpectedly accepted';
    EXCEPTION
        WHEN check_violation THEN
            NULL;
    END;
    RAISE NOTICE 'Parts 13–17: purchase link, payments, duplicate, negative stock, business FK, weighted average, rollback and production checks passed';
END $$;
ROLLBACK;
