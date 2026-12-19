-- =====================================================================
-- DEVELOPMENT-ONLY sample data (loaded only with the 'dev' profile).
-- All users share the dev password: Password@123  (BCrypt hash below).
-- =====================================================================

INSERT INTO branch (code, name) VALUES
    ('BLR-01', 'Bengaluru - Indiranagar'),
    ('DEL-01', 'Delhi - Connaught Place');

INSERT INTO app_user (branch_id, username, password_hash, role)
SELECT b.id, u.username, '$2a$10$4AQ82CEud3v1RspeTd4LsueWjViDftfVp7MkfagtWjc470pT7/2GO', u.role
FROM (VALUES
        ('BLR-01', 'manager.blr', 'MANAGER'),
        ('BLR-01', 'waiter.blr',  'WAITER'),
        ('DEL-01', 'manager.del', 'MANAGER'),
        ('DEL-01', 'waiter.del',  'WAITER')
     ) AS u (branch_code, username, role)
JOIN branch b ON b.code = u.branch_code;

INSERT INTO ingredient (name, normalized_name, base_unit) VALUES
    ('Paneer',        'paneer',        'GRAM'),
    ('Butter',        'butter',        'GRAM'),
    ('Wheat flour',   'wheat flour',   'GRAM'),
    ('Tomato puree',  'tomato puree',  'MILLILITRE'),
    ('Fresh cream',   'fresh cream',   'MILLILITRE'),
    ('Black lentils', 'black lentils', 'GRAM'),
    ('Basmati rice',  'basmati rice',  'GRAM'),
    ('Cumin seeds',   'cumin seeds',   'GRAM'),
    ('Chicken',       'chicken',       'GRAM'),
    ('Gulab jamun',   'gulab jamun',   'PIECE');

-- Stock (base units) and low-stock thresholds per branch.
INSERT INTO branch_inventory (branch_id, ingredient_id, quantity, low_stock_threshold)
SELECT b.id, i.id, s.quantity, s.threshold
FROM (VALUES
        ('BLR-01', 'paneer',        10000,  2000),
        ('BLR-01', 'butter',         5000,  1000),
        ('BLR-01', 'wheat flour',   20000,  5000),
        ('BLR-01', 'tomato puree',   4000,  1000),
        ('BLR-01', 'fresh cream',     600,  1000),
        ('BLR-01', 'black lentils',  8000,  2000),
        ('BLR-01', 'basmati rice',  15000,  3000),
        ('BLR-01', 'cumin seeds',     500,   100),
        ('BLR-01', 'chicken',        6000,  2000),
        ('BLR-01', 'gulab jamun',      40,    20),
        ('DEL-01', 'paneer',         3000,  2000),
        ('DEL-01', 'butter',          800,  1000),
        ('DEL-01', 'wheat flour',   25000,  5000),
        ('DEL-01', 'tomato puree',   5000,  1000),
        ('DEL-01', 'fresh cream',    3000,  1000),
        ('DEL-01', 'black lentils', 10000,  2000),
        ('DEL-01', 'basmati rice',  12000,  3000),
        ('DEL-01', 'cumin seeds',     400,   100),
        ('DEL-01', 'gulab jamun',     100,    20)
     ) AS s (branch_code, ingredient, quantity, threshold)
JOIN branch b ON b.code = s.branch_code
JOIN ingredient i ON i.normalized_name = s.ingredient;

INSERT INTO menu_item (branch_id, name, normalized_name, description, category, price, available)
SELECT b.id, m.name, lower(m.name), m.description, m.category, m.price, m.available
FROM (VALUES
        ('BLR-01', 'Paneer Butter Masala', 'Cottage cheese in creamy tomato gravy', 'MAIN',    280.00, TRUE),
        ('BLR-01', 'Butter Roti',          'Whole wheat flatbread with butter',     'BREAD',    40.00, TRUE),
        ('BLR-01', 'Dal Makhani',          'Slow-cooked black lentils',             'MAIN',    220.00, TRUE),
        ('BLR-01', 'Jeera Rice',           'Basmati rice tempered with cumin',      'RICE',    150.00, TRUE),
        ('BLR-01', 'Butter Chicken',       'Chicken in butter tomato gravy',        'MAIN',    320.00, FALSE),
        ('BLR-01', 'Gulab Jamun',          'Two pieces, served warm',               'DESSERT',  90.00, TRUE),
        ('DEL-01', 'Paneer Butter Masala', 'Cottage cheese in creamy tomato gravy', 'MAIN',    300.00, TRUE),
        ('DEL-01', 'Butter Roti',          'Whole wheat flatbread with butter',     'BREAD',    45.00, TRUE),
        ('DEL-01', 'Dal Makhani',          'Slow-cooked black lentils',             'MAIN',    240.00, TRUE),
        ('DEL-01', 'Jeera Rice',           'Basmati rice tempered with cumin',      'RICE',    160.00, TRUE),
        ('DEL-01', 'Gulab Jamun',          'Two pieces, served warm',               'DESSERT',  95.00, TRUE)
     ) AS m (branch_code, name, description, category, price, available)
JOIN branch b ON b.code = m.branch_code;

-- Recipes (per portion, base units). Same recipes in both branches.
INSERT INTO recipe_ingredient (menu_item_id, ingredient_id, quantity_per_portion)
SELECT mi.id, i.id, r.quantity
FROM (VALUES
        ('paneer butter masala', 'paneer',        200),
        ('paneer butter masala', 'butter',         30),
        ('paneer butter masala', 'tomato puree',  100),
        ('paneer butter masala', 'fresh cream',    30),
        ('butter roti',          'wheat flour',   100),
        ('butter roti',          'butter',         10),
        ('dal makhani',          'black lentils', 120),
        ('dal makhani',          'butter',         25),
        ('dal makhani',          'fresh cream',    40),
        ('dal makhani',          'tomato puree',   50),
        ('jeera rice',           'basmati rice',  150),
        ('jeera rice',           'cumin seeds',     5),
        ('jeera rice',           'butter',         10),
        ('butter chicken',       'chicken',       250),
        ('butter chicken',       'butter',         40),
        ('butter chicken',       'tomato puree',  120),
        ('butter chicken',       'fresh cream',    40),
        ('gulab jamun',          'gulab jamun',     2)
     ) AS r (item, ingredient, quantity)
JOIN menu_item mi ON mi.normalized_name = r.item
JOIN ingredient i ON i.normalized_name = r.ingredient;
