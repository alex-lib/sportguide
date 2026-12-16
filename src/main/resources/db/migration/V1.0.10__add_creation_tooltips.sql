-- Existing steps and completed tours belong to the first revision.
ALTER TABLE app_schema.tooltips ADD COLUMN revision INTEGER NOT NULL DEFAULT 1;
ALTER TABLE app_schema.tour_records ADD COLUMN shown_revision INTEGER NOT NULL DEFAULT 1;

INSERT INTO app_schema.tours (route, name)
VALUES ('/events', 'События'), ('/places', 'Места'), ('/coaches', 'Тренеры'), ('/joint-trainings', 'Тренировки')
ON CONFLICT (route) DO NOTHING;

-- Put the new step first, including on screens where the list is empty.
-- Reuse an existing creation step if the tour already has one.
WITH tips(route, content) AS (
    VALUES
        ('/events', 'Знаешь о спортивном событии? Нажми «+» и отправь его на проверку. Фото не нужно.'),
        ('/places', 'Нашёл зал или площадку? Нажми «+», укажи адрес и добавь фото. После проверки место появится в каталоге.'),
        ('/coaches', 'Проводишь тренировки? Нажми «+», заполни анкету тренера и добавь фото. После проверки её увидят в приложении.'),
        ('/joint-trainings', 'Ищешь компанию для тренировки? Нажми «+», укажи место и время. После проверки другие участники смогут тебе написать.')
)
INSERT INTO app_schema.tooltips (tour_id, position, target, content, placement, is_primary, revision)
SELECT t.id, COALESCE(
           MIN(s.position) FILTER (WHERE s.target IN ('[data-tour="fab-create"]', '[data-tour=''fab-create'']', '[data-tour=fab-create]', '.fab')),
           MIN(s.position) - 1, 1
       ),
       '[data-tour="fab-create"]', tips.content, 'top', TRUE, 2
FROM tips
JOIN app_schema.tours t ON t.route = tips.route
LEFT JOIN app_schema.tooltips s ON s.tour_id = t.id
GROUP BY t.id, tips.content
ON CONFLICT (tour_id, position) DO UPDATE
SET target = EXCLUDED.target, content = EXCLUDED.content, placement = EXCLUDED.placement,
    is_primary = EXCLUDED.is_primary, revision = EXCLUDED.revision;
