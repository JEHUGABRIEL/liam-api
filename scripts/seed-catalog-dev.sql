-- Catalogue visible sur le site existant, pour Neon dev apres V6.
BEGIN;
LOCK TABLE shop_product, restaurant_menu_item IN SHARE ROW EXCLUSIVE MODE;

INSERT INTO shop_product (slug, name, description, price, image_url, category, domain) VALUES
    ('casquette-liam', 'Casquette LIAM Groupe', 'Casquette ajustable brodée au logo LIAM Groupe. Disponible en noir et blanc.', 5000, '/images/Nos_produits/749354955_1658208996311419_3819724823827381595_n.jpg', 'Accessoires', 'liam-groupe'),
    ('sac-main-gfitness', 'Sac à main G-Fitness', 'Sac cabas en coton recyclé avec impression sérigraphiée G-Fitness. Idéal pour le sport et le quotidien.', 7000, '/images/Nos_produits/sacs/749652135_1658209169644735_5658764887506984283_n.jpg', 'Accessoires', 'g-fitness'),
    ('t-shirt-liam', 'T-shirt LIAM Groupe', 'T-shirt en coton bio, coupe standard, logo LIAM Groupe sérigraphié sur la poitrine. Plusieurs tailles disponibles.', 6000, '/images/Nos_produits/t_shirts/749354944_1658208942978091_7351098969532136844_n.jpg', 'Vêtements', 'liam-groupe')
ON CONFLICT (slug) WHERE slug IS NOT NULL DO NOTHING;

INSERT INTO restaurant_menu_item (name, description, category, price, image_url)
SELECT entry.* FROM (VALUES
    ('Beignets de manioc', 'Servis avec une sauce pili-pili maison', 'ENTREE', 1500, '/images/ogab/menu/viandes/477298492_1175434640955067_169714496242722070_n.jpg'),
    ('Salade de gombo', 'Gombo frais, tomate, oignon, citron vert', 'ENTREE', 1500, '/images/ogab/menu/viandes/476831715_1175434967621701_7374471415607115478_n.jpg'),
    ('Brochettes de bœuf', 'Marinade aux épices locales', 'ENTREE', 2000, '/images/ogab/menu/viandes/481295668_1192063702625494_7453928178350659803_n.jpg'),
    ('Ngunza (feuilles de manioc)', 'Mijoté à la viande de bœuf, riz blanc', 'PLAT', 3500, '/images/ogab/menu/viandes/477806116_1177421537423044_4425753917222172309_n.jpg'),
    ('Poulet Moambé', 'Sauce à la noix de palme, banane plantain', 'PLAT', 4000, '/images/ogab/menu/viandes/481817459_1192451379253393_3693422543224332807_n.jpg'),
    ('Poisson braisé', 'Capitaine grillé, attiéké, sauce tomate', 'PLAT', 4500, '/images/ogab/menu/poissons/476743183_1176866707478527_8961538709356112358_n.jpg'),
    ('Saka-Saka', 'Feuilles de manioc pilées, arachide, riz', 'PLAT', 3000, '/images/ogab/menu/viandes/479125158_1175434917621706_5041772538801672612_n.jpg'),
    ('Beignets sucrés', 'Servis chauds avec miel local', 'DESSERT', 1000, '/images/ogab/menu/viandes/477816060_1176846190813912_1134994849215330419_n.jpg'),
    ('Salade de fruits de saison', 'Ananas, mangue, papaye', 'DESSERT', 1500, '/images/ogab/menu/viandes/479187818_1176865460811985_5121735192033802936_n.jpg'),
    ('Jus de bissap', 'Fait maison, peu sucré', 'BOISSON', 1000, '/images/ogab/drinks/480593977_1182975440200987_1334761629428138187_n.jpg'),
    ('Jus de gingembre', 'Fait maison', 'BOISSON', 1000, '/images/ogab/drinks/481352488_1191077582724106_3638396413268265364_n.jpg'),
    ('Eau minérale', '50cl', 'BOISSON', 500, '/images/ogab/drinks/481469421_1192451435920054_9157719752898810166_n.jpg')
) AS entry(name, description, category, price, image_url)
WHERE NOT EXISTS (
    SELECT 1 FROM restaurant_menu_item existing
    WHERE existing.name = entry.name AND existing.category = entry.category
);

COMMIT;
