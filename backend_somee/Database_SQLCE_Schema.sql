-- ==============================================================================
-- PROJECT: Samgyupsal Ordering & Kitchen Management System
-- COURSE: CC106 Application Development & Emerging Technologies
-- AUTHOR: Maew
-- DATABASE ENGINE: Relational Database Schema (MS SQL CE / SQLite / MySQL)
-- DESCRIPTION: Database table structures, constraints, and standard operational queries.
-- ==============================================================================

-- ==============================================================================
-- TABLE CREATION (DDL)
-- ==============================================================================

-- 1. ORDERS TABLE: Tracks customer tickets, meals, meat cuts, sides, and statuses
CREATE TABLE [Orders] (
    [order_id] NVARCHAR(50) NOT NULL PRIMARY KEY,      -- Unique identifier (e.g. ORD-Table1-001)
    [table_code] NVARCHAR(50) NOT NULL,                -- Designated dining table (e.g. Table 1)
    [head_count] INT NOT NULL DEFAULT 2,               -- Number of guests seated at table
    [discount_count] INT NOT NULL DEFAULT 0,           -- Number of PWD / Senior Citizen guests (20% off)
    [set_meal] NVARCHAR(50) NOT NULL,                  -- Package tier: SET MEAL A, B, C, or custom
    [items_json] NTEXT NOT NULL,                       -- JSON array of ordered meats and side dishes
    [is_addon] INT NOT NULL DEFAULT 0,                 -- 0 = Initial starter meal, 1 = Refill add-on
    [status] NVARCHAR(50) NOT NULL DEFAULT 'PREPARING',-- Lifecycle: PREPARING, READY_FOR_PICKUP, SERVED, CHECKED_OUT
    [created_at] BIGINT NOT NULL                       -- Millisecond UNIX epoch timestamp
);
GO

-- 2. TABLE SESSIONS TABLE: Tracks 1-hour dining countdowns and time extensions
CREATE TABLE [TableSessions] (
    [table_code] NVARCHAR(50) NOT NULL PRIMARY KEY,    -- Designated dining table (e.g. Table 1)
    [timer_started] INT NOT NULL DEFAULT 0,            -- 0 = Waiting for food delivery, 1 = Active countdown
    [start_time] BIGINT NOT NULL DEFAULT 0,            -- Timestamp when first starter dish was served
    [expiry_time] BIGINT NOT NULL DEFAULT 0,           -- Timestamp when 60-minute session concludes
    [extension_fee] INT NOT NULL DEFAULT 0,            -- Accumulated time extension charges (+₱100, +₱180, +₱300)
    [is_paused] INT NOT NULL DEFAULT 0,                -- 0 = Active/Waiting, 1 = Paused (accident/hold)
    [paused_remaining_ms] BIGINT NOT NULL DEFAULT 0    -- Preserved remaining milliseconds when paused
);
GO

-- 3. SERVICE REQUESTS TABLE: Tracks floor assistance calls and checkout requests
CREATE TABLE [ServiceRequests] (
    [request_id] NVARCHAR(50) NOT NULL PRIMARY KEY,    -- Unique request ID
    [table_code] NVARCHAR(50) NOT NULL,                -- Table originating the call
    [message] NVARCHAR(255) NOT NULL,                  -- Request message (e.g. "Staff Assistance Needed")
    [is_checkout] INT NOT NULL DEFAULT 0,              -- 0 = General assistance call, 1 = Checkout request
    [total_bill] INT NOT NULL DEFAULT 0,               -- Computed total bill in Philippine Pesos (₱)
    [created_at] BIGINT NOT NULL                       -- Timestamp of request submission
);
GO

-- 4. CONFIG PRICING TABLE: Dynamic pricing configuration per guest
CREATE TABLE [ConfigPricing] (
    [config_id] INT NOT NULL PRIMARY KEY DEFAULT 1,
    [price_set_a] INT NOT NULL DEFAULT 499,            -- Set A Unlimited Pork: ₱499 / guest
    [price_set_b] INT NOT NULL DEFAULT 549,            -- Set B Pork + Cheese: ₱549 / guest
    [price_set_c] INT NOT NULL DEFAULT 599             -- Set C Pork + Beef + Cheese: ₱599 / guest
);
GO

-- 5. CONFIG AUTH TABLE: Staff and Administrator login passkeys
CREATE TABLE [ConfigAuth] (
    [config_id] INT NOT NULL PRIMARY KEY DEFAULT 1,
    [staff_passkey] NVARCHAR(50) NOT NULL DEFAULT '123', -- Backsite staff passkey
    [admin_passkey] NVARCHAR(50) NOT NULL DEFAULT '123'  -- Restaurant manager passkey
);
GO

-- ==============================================================================
-- STANDARD SYSTEM QUERIES (DML)
-- ==============================================================================

-- QUERY 1: Retrieve all active and completed customer orders
SELECT * FROM [Orders] 
ORDER BY [created_at] ASC;
GO

-- QUERY 2: Filter pending kitchen orders (Chef Station KDS display)
SELECT [order_id], [table_code], [head_count], [set_meal], [items_json], [is_addon] 
FROM [Orders] 
WHERE [status] = 'PREPARING';
GO

-- QUERY 3: Filter prepared orders waiting for delivery (Floor Station pickup queue)
SELECT [order_id], [table_code], [head_count], [set_meal], [items_json], [is_addon] 
FROM [Orders] 
WHERE [status] = 'READY_FOR_PICKUP';
GO

-- QUERY 4: Retrieve all orders for a specific dining table
SELECT * FROM [Orders] 
WHERE [table_code] = 'Table 1';
GO

-- QUERY 5: Check occupied tables with active dining sessions
SELECT DISTINCT [table_code] 
FROM [Orders] 
WHERE [status] != 'CHECKED_OUT';
GO

-- QUERY 6: Retrieve active table dining countdown timers
SELECT [table_code], [timer_started], [start_time], [expiry_time], [extension_fee] 
FROM [TableSessions] 
WHERE [timer_started] = 1;
GO

-- QUERY 7: Retrieve active customer assistance and checkout requests
SELECT * FROM [ServiceRequests] 
ORDER BY [created_at] ASC;
GO

-- QUERY 8: Financial Revenue summary by package tier
SELECT 
    [set_meal],
    COUNT(*) AS total_tables,
    SUM([head_count]) AS total_guests
FROM [Orders] 
WHERE [is_addon] = 0 AND [status] != 'CHECKED_OUT'
GROUP BY [set_meal];
GO
