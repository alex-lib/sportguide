package com.sport.service.bot.constants;

import java.util.Map;
import java.util.regex.Pattern;

public final class CommandsConstants {
    public static final String APPROVE_SUBMISSION = "CATALOG_OK:";
    public static final String REJECT_SUBMISSION = "CATALOG_NO:";
    public static final String APPROVE_LABEL = "✔️ Одобрить";
    public static final String REJECT_LABEL = "❌ Отклонить";
    public static final String REJECTION_PROMPT = "Ответьте на это сообщение причиной отказа по заявке №";
    public static final String REVIEW_PHOTO = "Фото к заявке №";
    public static final String REVIEW_APPROVED = "✅ Опубликовано";
    public static final String REVIEW_REJECTED = "Заявка отклонена";
    public static final String REVIEW_PROCESSED = "Заявка уже обработана";
    public static final String REVIEW_FAILURE = "Не удалось обработать заявку. Повторите попытку.";
    public static final String CALLBACK_MALE = "MALE";
    public static final String CALLBACK_FEMALE = "FEMALE";
    public static final String CALLBACK_TRUE = "true";
    public static final String CALLBACK_FALSE = "false";
    public static final String CALLBACK_DONE = "DONE";
    public static final String CANCEL_COMMAND = "/cancel";

    public static final String CREATING_TYPE = "creating";
    public static final String GETTING_TYPE = "getting";

    public static final String START = "start";
    public static final String START_DESCRIPTION = "Launch bot and save user's data to database or find there uploaded data";

    public static final String MENU = "menu";
    public static final String MENU_DESCRIPTION = "Show user menu with buttons";
    public static final String MENU_MESSAGE = "Меню бота ⬇\uFE0F";

    public static final String GET_PLACE = "get_place";
    public static final String GET_PLACE_DESCRIPTION = "Let user to get an appropriate sport places";
    public static final String NO_PLACES = "По выбранным параметрам места не найдены \uD83E\uDD37\u200D♂\uFE0F";

    public static final String GET_UPCOMING_EVENTS = "get_upcoming_events";
    public static final String GET_UPCOMING_EVENTS_DESCRIPTION = "Let subscribers get list of upcoming events";
    public static final String THERE_ARE_NO_EVENTS = "Ближайших событий нет \uD83E\uDD37\u200D♂\uFE0F";

    public static final String MORE_UPCOMING_EVENTS = "📅 Остальные события можно посмотреть в приложении — нажмите /app.";

    public static final String GET_NOTIFICATIONS = "get_notifications";
    public static final String GET_NOTIFICATIONS_DESCRIPTION = "Enable all notification categories";
    public static final String GET_NOTIFICATIONS_START_TEXT =
            """
🔔 <b>Все уведомления включены!</b> 🔔

⚙️ Получение отдельных видов уведомлений можно настроить в приложении: /app → «Настройки» → «Уведомления в Telegram».
""";
    public static final String STOP_NOTIFICATIONS = "stop_notifications";
    public static final String STOP_NOTIFICATIONS_DESCRIPTION = "Disable all optional notification categories";
    public static final String STOP_NOTIFICATIONS_STOP_TEXT =
            """
🔕 <b>Все уведомления отключены!</b> 🔕

⚙️ Если хотите получать только некоторые виды уведомлений, включите их в приложении: /app → «Настройки» → «Уведомления в Telegram».
""";

    public static final String SUPPORT_PROJECT = "support_project";
    public static final String SUPPORT_PROJECT_DESCRIPTION = "Give to subscriber info to support project";
    public static final String SUPPORT_PROJECT_TEXT =
            """
            \s
            USDT
            address: 0x53a43924e55251d4a73023a4ee0e7188ffc978fa
            network: Arbitrum One
            THANK YOU🙏
            \s""";

    public static final String CONTACT_ADMIN = "contact_admin";
    public static final String CONTACT_ADMIN_DESCRIPTION = "Let subscriber to contact admin";
    public static final String ENTER_TEXT = "📩 Напишите ваше предложение (ТОЛЬКО ТЕКСТ):";
    public static final String MESSAGE_SENT_TO_ADMIN = "Сообщение отправлено админу ✅";

    public static final String CREATE_PLACE = "create_place";
    public static final String CREATE_PLACE_DESCRIPTION = "Let admin create a new place";
    public static final String ENTER_PLACE_NAME = "\uD83D\uDD8A Введите название места:";
    public static final String ENTER_PLACE_ADDRESS = "\uD83D\uDD8A Введите адрес:";
    public static final String PLACE_NAME_IS_EXISTED =
            "Место с таким названием уже существует❗" + "\n" + "Попробуйте еще раз:";
    public static final String ENTER_PLACE_DESCRIPTION = "\uD83D\uDD8A Введите описание:";
    public static final String ENTER_PLACE_LINK = "\uD83D\uDD8A Введите сайт (или '-' если его нет):";
    public static final String ENTER_PLACE_COORDINATES =
            "\uD83D\uDCCD Введите координаты места, например их можно взять из Google maps (пример"
                    + " данных: 51.672628201614216, 39.261582161907924 или '-' если их нет):";
    public static final String SEND_PLACE_PHOTO = "\uD83D\uDDBC Отправьте фото:";
    public static final String SEND_PLACE_PHOTO_2 = "\uD83D\uDDBC Пожалуйста, отправьте фото:";
    public static final String PLACE_CREATED = "Место создано ✅";

    public static final String CREATE_COACH = "create_coach";
    public static final String CREATE_COACH_DESCRIPTION = "Let admin create a new coach";
    public static final String COACH_CREATED = "Тренер добавлен ✅";
    public static final String CREATE_COACH_CANCELLED = "Добавление тренера отменено ❌";
    public static final String ENTER_COACH_NAME = "Введите имя и фамилию тренера:";
    public static final String ENTER_COACH_SPORTS = "Выберите виды спорта (можно несколько), затем нажмите «Готово»:";
    public static final String ENTER_COACH_DESCRIPTION = "Введите описание тренера:";
    public static final String ENTER_COACH_AGE = "Введите возраст тренера (от 18 лет):";
    public static final String ENTER_COACH_SEX = "Выберите пол тренера:";
    public static final String ENTER_COACH_EXPERIENCE = "Введите стаж работы тренером в полных годах:";
    public static final String ENTER_COACH_EDUCATION = "Введите образование тренера:";
    public static final String ENTER_COACH_PHONE = "Введите телефон в формате +79991234567 или '-' без телефона:";
    public static final String ENTER_COACH_WORK_PLACES = "Введите точные названия мест работы, каждое с новой строки, или '-' без мест работы:";
    public static final String ENTER_COACH_MONTHS = "Введите срок размещения в месяцах (целое положительное число):";
    public static final String ENTER_COACH_VISIBILITY = "Показывать тренера на сайте?";
    public static final String ENTER_COACH_PHOTO = "Отправьте фото тренера. После загрузки анкета будет сохранена:";
    public static final String COACH_SPORT_REQUIRED = "Выберите хотя бы один вид спорта.";
    public static final String COACH_SAVE_RETRY = "Не удалось сохранить тренера. Отправьте фото ещё раз или отмените добавление: /cancel.";
    public static final String CREATE_COACH_CANCEL_HINT = "\n\nДля отмены: /cancel";
    public static final String COACH_SPORT_SELECTED_MARK = "✅ ";
    public static final String COACH_DONE_BUTTON = "Готово";
    public static final String COACH_MALE_BUTTON = "Мужчина";
    public static final String COACH_FEMALE_BUTTON = "Женщина";
    public static final String COACH_SHOW_BUTTON = "Да";
    public static final String COACH_HIDE_BUTTON = "Нет";
    public static final String ENTER_COACH_SUBSCRIBER =
            "Введите Telegram-никнейм тренера, например @username. Можно без @."
                    + " Тренер должен сначала нажать /start в этом боте; его Telegram"
                    + " ID будет определён автоматически.";
    public static final String COACH_SUBSCRIBER_NOT_FOUND =
            "Пользователь с таким никнеймом не найден в"
                    + " базе бота. Проверьте @username и"
                    + " попросите тренера нажать /start в"
                    + " этом боте, затем введите никнейм"
                    + " ещё раз.";
    public static final String PHONE_INVALID = "Введите телефон в формате +79991234567 или '-' без телефона.";
    public static final String COACH_WORK_PLACE_NOT_FOUND =
            "Одно из мест не найдено. Проверьте точные названия или отправьте '-'"
                    + " без мест работы.";
    public static final String COACH_EMPTY_PHOTO = "Empty photo";
    public static final String COACH_REQUIRED_FIELD = "Это поле обязательно для заполнения.";
    public static final String COACH_NUMBER_OUT_OF_RANGE = "Введите целое число от %s до %s.";

    public static final String DELETE_COACH = "delete_coach";
    public static final String DELETE_COACH_DESCRIPTION = "Let admin delete a coach";
    public static final String DELETING_COACH_INSTRUCTION =
            "Введите Telegram-никнейм тренера, которого хотите удалить, например @username. Можно"
                    + " без @.\n\n"
                    + "Для отмены: /cancel";
    public static final String COACH_NOT_FOUND_FOR_DELETION =
            "Тренер с таким никнеймом не найден. Проверьте @username и повторите ввод или /cancel"
                    + " для отмены.";
    public static final String DELETE_COACH_CANCELLED = "Удаление тренера отменено ❌";
    public static final String COACH_DELETED = "Тренер удалён ✅";

    public static final String DELETE_PLACE = "delete_place";
    public static final String DELETE_PLACE_DESCRIPTION = "Let admin to delete a created place";
    public static final String DELETING_PLACE_INSTRUCTION =
            "Удалить место можно только по точному имени ранее сохраненного места. "
                    + "Напишите название места, которое хотите удалить:";
    public static final String PLACE_DELETED = "Удаление места завершено ✅";

    public static final String CREATE_EVENT = "create_event";
    public static final String CREATE_EVENT_FROM_TEXT = "create_event_from_text";
    public static final String CREATE_EVENT_FROM_TEXT_DESCRIPTION = "Create an event from text using AI";
    public static final String EVENT_FROM_TEXT_START =
            "Пришлите текст с датой, названием, описанием, местом, адресом и районом. Время и"
                + " ссылку добавьте, если они известны. «15 декабря и 17 декабря» означает два"
                + " события: 15 и 17 декабря. Для диапазона напишите «с 15 по 17 декабря». Без даты"
                + " создание невозможно. Максимум 31 событие за один раз. После проверки события"
                + " сохранятся, а подписчики на события получат уведомления.\n"
                + "Для отмены: "
                    + CANCEL_COMMAND;
    public static final String EVENT_FROM_TEXT_MISSING_ITEM = "• Событие %d: %s.";
    public static final Map<String, String> EVENT_FROM_TEXT_FIELD_LABELS =
            Map.of(
                    "name",
                    "название",
                    "description",
                    "описание",
                    "date",
                    "дата",
                    "placeName",
                    "место проведения",
                    "address",
                    "адрес",
                    "district",
                    "район");
    public static final String EVENT_FROM_TEXT_PROCESSING = "🤖 Структурирую событие. Это может занять несколько минут.";
    public static final String EVENT_FROM_TEXT_INVALID =
            "Не удалось получить корректное событие. Пришлите полный исправленный текст: "
                    + "название, описание, дату, место, адрес и конкретный район. "
                    + "Если время известно, укажите его. Максимум 31 событие за один раз. "
                    + "События не сохранены. Для отмены: "
                    + CANCEL_COMMAND;
    public static final String EVENT_FROM_TEXT_DATE_REQUIRED =
            "В тексте нет даты события. Одного расписания по часам или дням недели недостаточно."
                    + " Укажите дату или диапазон дат, например «с 15 по 17 декабря», и отправьте"
                    + " текст заново.";
    public static final String EVENT_FROM_TEXT_FAILED =
            "Не удалось обработать событие. Попробуйте отправить текст ещё раз или используйте"
                    + " /create_event.";
    public static final String EVENT_FROM_TEXT_CANCELLED = "Создание события из текста отменено.";
    public static final String EVENT_FROM_TEXT_PRIVATE_CHAT = "Создавайте событие в личном чате с ботом.";
    public static final String EVENT_FROM_TEXT_BUSY = "Предыдущее событие ещё обрабатывается. Дождитесь результата.";
    public static final String EVENT_FROM_TEXT_ADMIN_ONLY = "Эта команда доступна только администратору.";
    public static final String CREATE_EVENT_DESCRIPTION = "Let admin to create a new event";
    public static final Pattern DATE_PATTERN = Pattern.compile("^([1-9]\\d{3})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$");
    public static final Pattern TIME_PATTERN = Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)$");
    public static final String ENTER_EVENT_NAME = "\uD83D\uDD8A Введите наименование события:";
    public static final String ENTER_EVENT_ADDRESS = "\uD83D\uDD8A Введите адрес:";
    public static final String EVENT_NAME_IS_EXISTED =
            "\uD83D\uDD8A Такое наименовение события уже существует.\n"
                    + " Введите другое наименование события:";
    public static final String ENTER_EVENT_DESCRIPTION = "\uD83D\uDD8A Введите описание:";
    public static final String ENTER_EVENT_LINK = "\uD83D\uDD8A Введите ссылку на событие (или '-' если нет):";
    public static final String ENTER_EVENT_PLACE = "\uD83D\uDD8A Введите имя места где будет организовано событие:";
    public static final String ENTER_EVENT_DATE = "\uD83D\uDD8A Введите дату в формате YYYY-MM-DD:";
    public static final String EVENT_DATE_IS_INVALID = "Неверный формат даты.\nВведите дату в формате YYYY-MM-DD:";
    public static final String ENTER_EVENT_TIME = "\uD83D\uDD8A Введите время в формате HH:mm:";
    public static final String EVENT_TIME_IS_INVALID = "Неверный формат времени.\nВведите время в формате HH:mm:";
    public static final String DATA_IS_RECEIVED = "Все данные получены.\nСоздаю событие ⏳";
    public static final String EVENT_CREATED = "Событие создано ✅";

    public static final String DELETE_EVENT = "delete_event";
    public static final String DELETE_EVENT_DESCRIPTION = "Let admin to delete a created event";
    public static final String DELETING_EVENT_INSTRUCTION =
            "Удалить событие можно только по точному имени ранее сохраненного события. "
                    + "Напишите название события, которое хотите удалить:";
    public static final String EVENT_DELETED = "Удаление события завершено ✅";

    public static final String SEND_MESSAGE_TO_ALL_USERS = "send_message_to_all_users";
    public static final String SEND_MESSAGE_TO_ALL_USERS_DESCRIPTION = "Let admin send message to all users";
    public static final String ENTER_TEXT_TO_SEND_TO_ALL_USERS = "📩 Напишите, что вы хотите отправить подписчикам:";
    public static final String SEND_PHOTO_TO_SEND_TO_ALL_USERS = "\uD83D\uDDBC Отправьте фото или картинку (или - если картинки/фото нет):";
    public static final String SEND_PHOTO_TO_SEND_TO_ALL_USERS_2 = "\uD83D\uDDBC Пожалуйста, отправьте фото (или - если картинки/фото нет):";
    public static final String NO_PHOTO = "-";
    public static final String MESSAGE_SENT_TO_ALL_USERS = "Сообщение отправлено всем пользователям ✅";
    public static final String MESSAGE_SENT = "Сообщение отправлено всем пользователям ✅";

    public static final String GET_USERS_COUNT = "get_users_count";
    public static final String GET_USERS_COUNT_DESCRIPTION = "Let admin get count of users";
    public static final String GET_USERS_COUNT_TEXT = "\uD83E\uDDEE Количество юзеров: ";

    public static final String GET_SUBSCRIPTIONS_COUNT = "get_subscriptions_count";
    public static final String GET_SUBSCRIPTIONS_COUNT_DESCRIPTION = "Let admin to get count of subscriptions to get notifications";
    public static final String GET_SUBSCRIPTIONS_COUNT_TEXT = "\uD83E\uDDEE Количество подписок на получение событий: ";

    public static final String CREATE_TRAINING_PROGRAM = "create_training_program";
    public static final String CREATE_TRAINING_PROGRAM_DESCRIPTION = "Let users to create training program by ai agent";
    public static final String CREATE_TRAINING_PROGRAM_START_TEXT =
            """
\s
Введите вид спорта/навык или группу/группы мышц, для которой хотите получить тренировку 🧠

Также вы можете указать дополнительные пожелания, например: сообщить о наличии травм, желаемое время тренировки, сведения о предыдущей тренировки.

<b>Пример:</b> <i>Тренировка для грудных и трицепса, без прыжков, дома.</i>

Для отмены нажмите /cancel
Одна генерация в 24 часа. Для администратора ограничений нет.
\s""";
    public static final String CREATE_TRAINING_PROGRAM_CANCEL = CANCEL_COMMAND;
    public static final String CREATE_TRAINING_PROGRAM_CANCEL_TEXT = "Создание тренировки отменено ❌";
    public static final String CREATE_TRAINING_PROGRAM_CREATING_TEXT = "Создаю программу тренировки... Это может занять до 30 секунд 🔄";
    public static final String CREATE_TRAINING_PROGRAM_ERROR =
            """
            \s
            Не удалось создать программу тренировки. Попробуйте ещё раз позже.
            Убедитесь, что ваш запрос понятен и содержит достаточно информации ❌
            \s""";

    public static final String GREETING_MESSAGE =
            """
            👋 <b>Добро пожаловать в SportGuide!</b>

            Спортивная жизнь Воронежа в Telegram.

            📍 Спортивных мест в каталоге — <b>%d</b>
            🗺 Интерактивная карта с поиском мест поблизости
            📅 Афиша спортивных событий
            🔎 Удобный поиск и фильтры
            🤝 Поиск компании и создание совместных тренировок
            🏅 Подбор тренеров и прямая связь с ними
            🤖 Персональные тренировки от ИИ
            🌤 Прогноз погоды для планирования тренировок
            🔔 Персональная настройка уведомлений

            ➕ <i>Предложи место или событие, создай совместную тренировку или заполни анкету тренера. Для этого нажми «+» в правом нижнем углу нужного раздела приложения.</i>

            💬 <i>По вопросам сотрудничества выбери «Связаться с админом» в меню бота.</i>""";

    public static final String APP = "app";
    public static final String APP_DESCRIPTION = "Open SportGuide Web App";
    public static final String APP_MESSAGE = "Открой SportGuide или забери стикеры 👇";
    public static final String APP_BUTTON_TEXT = "🚀 Открыть SportGuide";
    public static final String STICKERS_BUTTON_TEXT = "🎁 Забрать стикеры";
    public static final String STICKERS_URL = "https://t.me/addstickers/SportGuide";
}
