#!/usr/bin/env python3
"""
Everyday Ukrainian IT, internet, gaming and music slang made from English words: задеплоїв, запушила,
комітів, тасці, дефолтного, кринжовий, відосик... No spelling dictionary has it, but it follows normal Ukrainian grammar, so
every form can be generated from a short list of stems.

    from uk_slang import words, verbs, nouns      (used by build_dict.py and context/slang_text.py)
    python3 tools/uk_slang.py                     (prints them all)

Counts say how common a word is, on the same scale as the subtitle counts in build_dict.py.
"""

# Below about 28 autocorrect never turns another word into this one, so rare slang stays out of the way.
COMMON, USUAL, RARE = 300, 90, 25

# stem, class, count, prefixes ("" = without). Classes: и = -ити, а = -ати, у = -увати, н = -нути.
VERBS = """
деплої и C -,за,пере,ви,на,по,роз,до,від
пуш и C -,за,пере,на,до,від,ви
пуш н U -,за
коміт и C -,за,пере,на,до
коміт н R -,за
мердж и C -,за,пере,с,по,до,в
мердж н R -,за
реліз и C -,за,ви,пере,по
фікс и C -,по,за,пере,до,ви
фікс у R -,за
хотфікс и R -,за,по
дебаж и C -,за,від,по,про
дебаг а R -,по,за
апрув и C -,за,по
апрув н R -
тест и C -,по,про,за,пере,від,до
білд и C -,за,пере,с,по
хост и U -,за,пере
рестарт и C -,за,пере,по
рестарт н R -
ребут а U -,пере
ребут н R -
форк а U -,за
форк н U -
пул и U -,за,с,під,на
пул н U -,за,с
ребейз и U -,за,по
ребейз н R -
сквош и U -,за
стеш и R -,за
скейл и U -,за,про,по
мок а R -,за
лог а R -,за,про
лог у C -,за,про
парс и C -,за,рас,роз,про,по
кеш у C -,за
копіпаст и C -,за,на,с
чекаут и U -,за
чекін и R -,за
чекн н C -
юз а C -,за,по
юз н R -
гугл и C -,за,по,на,про
ґугл и R -,за,по,на
ґугл н R -
гугл н R -
пост и C -,за,по,на,пере,репо
репост и U -,за
репост н R -
лайк а C -,за,по,об
лайк н C -
дизлайк н R -
шер и C -,за,по,роз,під
шар и C -,роз,за,по
скрол и C -,про,за,до
скрол н R -,про
свайп а U -,про
свайп н C -
клік а U -,за,по,на,про
клік н C -
тап а U -,по
тап н C -
скрін и C -,за,по,на
скрін н R -,за
скріншот и U -,за
бан и C -,за,роз,по
фолов и U -,за,роз
донат и C -,за,по
донат н R -
хейт и C -,за,по
тролі и R -,за,по
трол и C -,за,по
апдейт и C -,за,про,по
апдейт н U -
апгрейд и C -,за,про
апгрейд н R -
апн н U -
даунгрейд и R -,за
інстал и U -,за,пере,про
сетап и U -,за,пере
конфіг а R -,за
конфіг у U -,за,пере
конфіж и R -,за,пере,с
стоп а R -,за
стопн н C -
кіль н U -
шедул и U -,за,пере
менедж и C -,за,по
аплоад и U -,за,пере
аплоад н R -
даунлоад и R -,за
бекап и C -,за,про,з
бекап н R -
ролбеч и U -,за
ролбек н R -
тег а C -,за,по,про
тег н C -
таг а R -,за
лінк у U -,за,при,пере,с
лінкан н R -
рендер и C -,за,від,по,пере
компіл и C -,за,пере,с,по
рефактор и C -,за,від,по,пере
оптимайз и R -,за,по
профайл и R -,за,по
траблшут и R -,за,по
естімейт и C -,за,по,пере
аутсорс и U -,за
онборд и U -,за
офер и R -,за
рекрут и U -,за
хант и U -,за,с
скіп а U -,за,про,по
скіп н C -
фейл и C -,за,с,по
фейл н C -
краш и U -,за,с,по
краш н C -
фріз и U -,за
фріз н U -
чіл и C -,за,по
промпт и U -,за,на
файнтюн и U -,за
файнтюн н R -
докериз у U -,за
контейнериз у U -,за
пінг а C -,за,по,про
пінган н C -
пінг н C -
ддос и U -,за
трек а C -,за,по,від
репорт и C -,за,від,по
репорт н U -
ескалейт и U -,за
синк а U -,за,по,с
синк н U -,за
синхрон и R -,за
імпорт и R -,за,про
експорт и R -,за,про
дроп а U -,за
дроп н C -
інсерт и U -,за
інсерт н R -
селект и R -,за
девелоп и U -,за
код и C -,за,на,по,про,пере
скрипт у U -,за
фотошоп и U -,за,від,при
мап и C -,за,пере,роз,при
мап н R -,за
бінд и U -,за,пере,при
тригер и C -,за,по
тригер н U -
інжект и U -,за
екстенд и R -,за
оверрайд и U -,за
оверрайд н R -
кастом и U -,за
каст и U -,за,с
стрім и C -,за,по
стрім н R -
семпл и U -,за,на
апскейл и U -,за
апскейл н R -
мігр у U -,за,пере,с,по
валід у U -,за,про,від
спам и C -,за,на,по
модер и C -,за,про
тікет и R -,за
асайн и C -,за,пере
асайн н C -,за
резолв и C -,за,по
резолв н U -
реопен и R -,за
реджект и U -,за
реджект н C -,за
кенсел и U -,за
бук а U -,за
плейс и R -,за
драйв и U -,за
перформ и U -,за
імплемент и C -,за,до
імплемент н R -
дизайн и C -,за,пере,на,про
верст а C -,за,пере,на,с,до
лонч и U -,за
лончн н R -
слак а R -,за
слак н U -
зум и U -,за,по
зум н R -
тайп а R -,за,на
сейв и C -,за,пере
сейв н C -
релоад и U -,за
релоад н C -
ревертн н U -
реверт и C -,за
рев'ю у C -,за,по,про,пере
рев'юв н R -
спідран и R -,за
флеш и R -,за
прошив а U -,за,пере
рут а U -,за
рутан н R -
лінт и R -,за
лаг а C -,за,по,при
глюч и C -,за,при,по
хакн н C -
хак а U -,за,роз,с,по,ви
скач а C -,по
качн н R -
вейп и R -,за
кріндж и U -,за,по
рофл и U -,за,по
флекс и U -,за,по
кайф у U -,за,по
чат и C -,за,по,на
войс и U -,за,на
зашквар и R -
хайп и C -,за,роз
хайп у U -
кринж и C -,за,по
кринж у U -
лут а C -,за,по
фарм и C -,на,за,по
рандом и R -,за
спойлер и C -,за,на,про
тус и C -,по,за,від
лаж а C -,на
чітер и R -
гейм и U -,по,за
логін и C -,за,пере,роз
лів н U -
агр и U -,за,роз
мут и U -,за,роз
інвайт и U -,за
вайб и U -,по
майн и C -,на,по
своп а R -,по
скрім и R -
гроул и R -
мош и U -,по
слем и U -,по
созвон и C -
""".strip()

# nominative, class, count. Classes: m = masculine thing, ma = masculine person, f = feminine,
# f:XXX = feminine with this genitive plural, 0 = never changes.
NOUNS = """
деплой m C
деплоймент m U
коміт m C
реліз m C
баг m C
багфікс m U
багрепорт m U
багтрекер m U
фікс m C
хотфікс m C
тікет m C
білд m C
білдер m R
пуш m C
мердж m C
реквест m C
пулреквест m C
мерджреквест m U
репо 0 C
рев'ю 0 C
прев'ю 0 C
сервак m C
бекенд m C
бек m U
бекендер ma U
бекендщик ma R
фронтенд m C
фронт m U
фронтендер ma U
фулстек m U
девопс ma C
дев ma U
девелопер ma C
кодер ma U
кодинг m U
тестер ma C
тестинг m U
автотест m C
юніттест m U
мітинг m C
стендап m C
дейлік m C
дейлі 0 C
ретро 0 C
спринт m C
беклог m C
скоуп m C
естімейт m C
естімейшн m U
фідбек m C
бранч m C
бранча f:бранч U
мейн m U
майстер m R
прод m C
продакшн m C
продакшен m U
стейдж m C
стейджинг m C
енв m U
енвайронмент m U
докер m C
докерфайл m U
кубер m C
кубернетіс m U
кубернетес m U
кластер m C
лог m C
дамп m C
кеш m C
трейс m U
стектрейс m U
дебаг m C
дебагер m U
парсер m C
скрипт m C
конфіг m C
темплейт m C
ендпоінт m C
респонс m C
пейлоад m U
токен m C
логін m C
логаут m U
юзер ma C
юзернейм m U
адмін ma C
сисадмін ma C
адмінка f:адмінок C
акаунт m C
профайл m U
дашборд m C
віджет m C
плагін m C
фреймворк m C
ліба f:ліб C
апдейт m C
апгрейд m C
даунгрейд m R
патч m C
патчноут m R
чейнджлог m C
роадмап m U
роадмапа f:роадмап U
майлстоун m U
онбординг m C
офер m C
рейт m C
тімлід ma C
техлід ma C
проджект ma U
проджектменеджер ma R
продакт ma U
продактовнер ma U
овнер ma U
стейкхолдер ma C
джун ma C
джуніор ma C
мідл ma C
сеньйор ma C
синьйор ma C
фрілансер ma C
фріланс m C
аутсорс m C
аутстаф m U
стартап m C
стартапер ma U
кейс m C
юзкейс m C
флоу 0 C
воркфлоу 0 C
пайплайн m C
тригер m C
хук m U
вебхук m C
крон m U
інстанс m C
волюм m U
бекап m C
ролбек m C
даунтайм m U
аптайм m U
балансер m U
проксі 0 C
фаєрвол m C
хостинг m C
лендинг m C
лендос m R
чатбот m C
бот ma C
промпт m C
датасет m C
інференс m U
ембедінг m U
рендер m C
рендеринг m U
драйвер m C
ебілд m U
оверлей m U
десктоп m C
лептоп m U
лаптоп m U
роутер m C
свіч m U
таска f:тасок C
сабтаска f:сабтасок U
фіча f:фіч C
джоба f:джоб C
апка f:апок C
прога f:прог C
тулза f:тулз C
тула f:тул U
дока f:док C
апішка f:апішок C
айпішка f:айпішок U
апі 0 C
айпі 0 C
айді 0 C
айдішка f:айдішок U
айдішнік m U
урл m C
урла f:урл R
юай 0 U
юікс m R
сторі 0 C
епік m U
легасі 0 C
демо 0 C
демка f:демок C
скрін m C
скріншот m C
скролінг m U
лайк m C
дизлайк m C
репост m C
сабскрайб m R
підписник ma R
фоловер ma C
хейтер ma C
хейт m C
стрім m C
стрімер ma C
донат m C
контент m C
мейл m C
імейл m C
лінк m C
лінка f:лінок U
хештег m C
тег m C
нотифікація f:нотифікацій C
дедлайн m C
бейджик m U
левел m C
скіл m C
софтскіли 0 U
хардскіли 0 U
воркшоп m C
вебінар m C
мітап m C
нетворкінг m C
сек'юріті 0 U
пентест m U
фішинг m C
спам m C
спамер ma C
хакер ma C
хакатон m C
ноут m C
вайфай m C
блютуз m C
геймпад m C
апстрім m U
форк m C
клієнт ma C
рефакторинг m C
код m C
кодстайл m U
лінтер m C
монорепо 0 U
монорепа f:монореп R
мікросервіс m C
контейнер m C
імедж m C
неймспейс m C
нода f:нод C
інгрес m U
сервіс m C
кредли 0 U
креденшали 0 U
креди 0 U
пермішн m U
пермішени 0 U
аутентифікація f:аутентифікацій C
авторизація f:авторизацій C
сесія f:сесій C
куки 0 C
мокап m C
вайрфрейм m U
макет m C
верстка f:версток C
дизайн m C
дизайнер ma C
ейчар ma C
ейчарка f:ейчарок C
рекрутер ma C
рекрутерка f:рекрутерок C
співбесіда f:співбесід C
айті 0 C
айтішник ma C
айтішниця f:айтішниць U
айтішка f:айтішок R
кріндж m C
рофл m C
вайб m C
движ m C
хайп m C
краш m C
мемас m C
трешак m U
топчик m C
кринж m C
жиза f:жиз C
інста f:інст C
сторіс 0 C
комент m C
влог m C
відос m C
відосик m C
гіфка f:гіфок C
стікер m C
плейлист m C
телек m C
телик m C
магаз m U
кешбек m C
інвайт m U
ютуб m C
ютубер ma C
фейсбук m C
вотсап m C
ватсап m C
телега f:телег C
діскорд m C
слак m C
нетфлікс m C
спотіфай m C
твітч m U
редіт m R
лінукс m C
віндовс m U
вінда f:вінд C
убунту 0 U
дебіан m U
гента f:гент R
гітхаб m C
гітлаб m C
чатгпт 0 U
джеміні 0 U
нейронка f:нейронок C
відюха f:відюх C
проц m C
оперативка f:оперативок C
материнка f:материнок C
клава f:клав C
монік m U
рутер m U
смартвотч m R
айпад m C
макбук m C
аймак m R
апстор m U
плеймаркет m C
тачпад m U
юсб 0 C
ссд 0 C
впн 0 C
фпв 0 U
екофлоу 0 C
пауербанк m U
павербанк m C
блекаут m C
прильот m C
донер m C
чізбургер m C
раф m U
флетвайт m U
моккачіно 0 R
капучіно 0 C
латте 0 C
панкейк m C
капкейк m U
боул m U
шаверма f:шаверм C
самса f:самс U
хотдог m C
чізкейк m C
авокадік m R
чітер ma C
читер ma U
чіт m C
ачівка f:ачівок C
лутбокс m U
респаун m U
спідран m U
геймплей m C
босфайт m U
нуб ma U
івент m C
шутер m C
сетинг m U
сеттинг m U
туторіал m C
гайдлайн m C
косплеєр ma U
стім m C
плойка f:плойок U
рандом m C
скрім m R
мерч m C
лузер ma C
інфлюенсер ma C
подкастер ma U
черлідер ma U
стажер ma C
жлоб ma U
старпер ma U
чел ma C
чєл ma R
тіп ma U
фрік ma U
шафер ma R
хедлайнер ma C
латинос ma R
ухилянт ma C
ждун ma U
релакс m C
софт m C
передоз m R
притон m R
вкладиш m R
прикид m R
прибамбас m R
девайс m C
дроїд ma R
торрент m C
торент m C
спойлер m C
фанфік m U
сіквел m U
приквел m U
мультивсесвіт m U
метавсесвіт m U
слайдер m C
кліпарт m R
лейбл m C
мікрочіп m U
чатрум m R
бумбокс m R
челендж m C
екшен m C
екшн m U
коучинг m C
кейтеринг m U
хакінг m R
краудфандинг m U
фандрейзинг m U
флешбек m C
лайфхак m C
бекграунд m U
рінгтон m U
твітер m C
ресепшен m C
ресепшн m U
танцпол m C
мейнстрім m U
екстрім m U
тачдаун m R
смурф ma R
шмон m R
дурдом m C
двіж m C
чіл m C
респект m C
тріп m U
уїкенд m U
вікенд m C
лоукост m C
чекін m C
букінг m C
спецназ m C
петріот m U
хімарс m U
гроулінг m U
скримінг m U
гроул m R
мошпіт m U
риф m U
рифф m R
сетліст m U
саундчек m C
дезметал m U
блекметал m U
трешметал m U
фолкметал m U
паверметал m U
металкор m U
дезкор m U
бластбіт m R
брейкдаун m R
комп m C
новус m U
созвон m C
ремоут m C
сіньйор ma C
оффер m U
плейстейшн m U
крінж m U
презентаха f:презентах U
коп ma C
мозкоправ ma R
кайфолом ma R
металюга f:металюг U
мош m U
бласт m R
техрайдер m R
рольовка f:рольовок U
атбшка f:атбшок R
лідл m U
макдак m U
айкос m U
манхва f:манхв R
хайпожер ma U
шипер ma R
симп ma R
нубас ma R
мут m U
тцкашник ma U
хавчик m R
триатлон m R
опохмел m R
велнес m R
""".strip()

ADJECTIVES = """
дефолтн C
кастомн C
продов C
продакшнов U
девов U
девелоперськ U
стейджингов R
бекендов U
фронтендов U
серверн C
клієнтськ C
юзерськ U
адмінськ U
забагован C
багован U
скейлабельн U
респонсивн U
таргетован C
онлайнов U
офлайнов U
лагаюч R
кросплатформен U
кросбраузерн U
опенсорсн C
девопсівськ R
тестов C
релізн U
мобільн C
десктопн C
крінжов C
кріпов C
токсичн C
хайпов C
топов C
фейков C
айтішн C
кринжов C
трешов C
мемн C
рандомн C
хардкорн U
клікабельн C
офігенн C
афігенн R
лайтов C
чілов C
вайбов C
читерськ U
""".strip()

LEVEL = {"C": COMMON, "U": USUAL, "R": RARE}
VOWELS = "аеєиіїоуюя"
HUSHERS = "жчшщ"


def _ends(s, *tails):
    return any(s.endswith(t) for t in tails)


def _softened(s):
    """The stem before -у/-ю and -ений: комітити → коміч-, білдити → білдж-, апрувити → апрувл-."""
    for a, b in (("ст", "щ"), ("зд", "ждж"), ("т", "ч"), ("дж", "дж"), ("д", "дж"), ("з", "ж"), ("с", "ш")):
        if s.endswith(a):
            return s[:-len(a)] + b
    if s[-1] in "бпвмф":
        return s + "л"
    return s


ADJ_ENDINGS = {"m.nom": "ий", "f.nom": "а", "n.nom": "е", "p.nom": "і", "m.gen": "ого", "m.dat": "ому",
               "m.ins": "им", "m.loc": "ім", "f.gen": "ої", "f.dat": "ій", "f.acc": "у", "f.ins": "ою",
               "p.gen": "их", "p.ins": "ими"}


def adjective(stem):
    return {slot: stem + e for slot, e in ADJ_ENDINGS.items()}


def _participle(out, stem):
    for slot, w in adjective(stem).items():
        out["part." + slot] = w
    out["imps"] = stem + "о"


def conjugate(stem, cls):
    """slot → form, without a prefix. Slots are shared by all classes, so forms can stand in for each other."""
    o = {}
    if cls == "и" and stem[-1] == "ї":  # деплоїти
        b = stem[:-1]
        o.update({"inf": stem + "ти", "inf2": stem + "ть", "1s": b + "ю", "2s": stem + "ш", "3s": stem + "ть",
                  "1p": stem + "мо", "2p": stem + "те", "3p": b + "ять", "m": stem + "в", "f": stem + "ла",
                  "n": stem + "ло", "p": stem + "ли", "imp": b + "й", "imp1p": b + "ймо", "imp2p": b + "йте",
                  "conv": stem + "вши", "ger": b + "ячи"})
        _participle(o, b + "єн")
    elif cls == "и":
        soft = _softened(stem)
        husher = soft[-1] in HUSHERS
        hard = stem[-1] in HUSHERS
        third = stem + ("ать" if hard else "лять" if stem[-1] in "бпвмф" else "ять")
        o.update({"inf": stem + "ити", "inf2": stem + "ить", "1s": soft + ("у" if husher else "ю"),
                  "2s": stem + "иш", "3s": stem + "ить", "1p": stem + "имо", "1p2": stem + "им", "2p": stem + "ите",
                  "3p": third, "m": stem + "ив", "f": stem + "ила", "n": stem + "ило", "p": stem + "или",
                  "imp": stem + "и", "imp1p": stem + "імо", "imp2p": stem + "іть", "conv": stem + "ивши",
                  "ger": third[:-2] + "чи"})
        if stem[-1] in "тдзснл" and not _ends(stem, "ст", "кс", "нт", "рт", "пт", "кт", "нд", "нс", "рс", "гл", "пл", "фл"):
            o.update({"imp.b": stem + "ь", "imp1p.b": stem + "ьмо", "imp2p.b": stem + "ьте"})
        if hard:
            o.update({"imp.b": stem, "imp1p.b": stem + "мо", "imp2p.b": stem + "те"})
        _participle(o, soft + "ен")
        if soft != stem:
            o.update({k + ".c": v for k, v in conjugate_part(stem + "ен").items()})  # пофіксений, too
            o["1s.c"] = stem + "ю"
    elif cls == "а":
        o.update({"inf": stem + "ати", "inf2": stem + "ать", "1s": stem + "аю", "2s": stem + "аєш", "3s": stem + "ає",
                  "3s2": stem + "а", "1p": stem + "аємо", "1p2": stem + "аєм", "2p": stem + "аєте", "3p": stem + "ають",
                  "m": stem + "ав", "f": stem + "ала", "n": stem + "ало", "p": stem + "али", "imp": stem + "ай",
                  "imp1p": stem + "аймо", "imp2p": stem + "айте", "conv": stem + "авши", "ger": stem + "аючи"})
        _participle(o, stem + "ан")
    elif cls == "у":
        v = "в" if stem[-1] == "ю" else "ув"  # рев'ювати, кешувати
        u = "" if stem[-1] == "ю" else "у"
        o.update({"inf": stem + v + "ати", "inf2": stem + v + "ать", "1s": stem + u + "ю", "2s": stem + u + "єш",
                  "3s": stem + u + "є", "1p": stem + u + "ємо", "2p": stem + u + "єте", "3p": stem + u + "ють",
                  "m": stem + v + "ав", "f": stem + v + "ала", "n": stem + v + "ало", "p": stem + v + "али",
                  "imp": stem + u + "й", "imp1p": stem + u + "ймо", "imp2p": stem + u + "йте",
                  "conv": stem + v + "авши", "ger": stem + u + "ючи"})
        if u:
            _participle(o, stem + "ован")
            o["noun"] = stem + "ування"
    elif cls == "н":
        # стопн-, but also the emphatic пінган- (пінганути)
        n = stem if stem.endswith("ан") or (stem[-1] == "н" and stem[-2:-1] not in VOWELS) else stem + "н"
        o.update({"inf": n + "ути", "inf2": n + "уть", "1s": n + "у", "2s": n + "еш", "3s": n + "е", "1p": n + "емо",
                  "2p": n + "ете", "3p": n + "уть", "m": n + "ув", "f": n + "ула", "n": n + "уло", "p": n + "ули",
                  "imp": n + "и", "imp1p": n + "імо", "imp2p": n + "іть", "conv": n + "увши"})
        _participle(o, n + "ут")
    return o


def conjugate_part(stem):
    o = {}
    _participle(o, stem)
    return o


REFLEXIVE = "inf 1s 1s.c 2s 3s 1p 2p 3p m f n p imp imp.b imp2p imp2p.b".split()


def reflexive(forms):
    """залогінити → залогінитися, залогінитись..."""
    o = {}
    for slot in REFLEXIVE:
        f = forms.get(slot)
        if f:
            if slot == "3s" and f[-1] in VOWELS:  # кешує → кешується
                f += "ть"
            o[slot] = f + "ся"
            if f[-1] in VOWELS:
                o[slot + ".сь"] = f + "сь"
    return o


def _join(prefix, stem):
    if prefix.endswith("з") and stem[0] in "кпстхф":  # здебажити, but сфейлити
        return prefix[:-1] + "с" + stem if prefix == "з" else prefix + stem
    return prefix + stem


def decline(w, cls):
    o = {}
    if cls == "0":
        return {"0": w}
    if cls in ("m", "ma"):
        person = cls == "ma"
        if w[-1] == "й":
            b = w[:-1]
            o.update({"s.nom": w, "s.gen": b + "ю", "s.dat": b + "єві", "s.ins": b + "єм", "s.loc": b + "ї",
                      "p.nom": b + "ї", "p.gen": b + "їв", "p.dat": b + "ям", "p.ins": b + "ями", "p.loc": b + "ях"})
        elif w[-1] in HUSHERS:
            o.update({"s.nom": w, "s.gen": w + "у", "s.gen2": w + "а", "s.dat": w + "еві", "s.ins": w + "ем",
                      "s.loc": w + "і", "p.nom": w + "і", "p.gen": w + "ів", "p.dat": w + "ам", "p.ins": w + "ами",
                      "p.loc": w + "ах"})
        else:
            o.update({"s.nom": w, "s.gen": w + ("а" if person else "у"), "s.gen2": w + ("у" if person else "а"),
                      "s.dat": w + "ові", "s.ins": w + "ом", "p.nom": w + "и", "p.gen": w + "ів", "p.dat": w + "ам",
                      "p.ins": w + "ами", "p.loc": w + "ах"})
            if w[-1] not in "кгхґ":
                o["s.loc"] = w + "і"
        return o
    genpl = cls[2:]
    b, e = w[:-1], w[-1]
    if e == "я":  # сесія, нотифікація, айтішниця
        i = "ї" if b[-1] in VOWELS else "і"
        o.update({"s.nom": w, "s.gen": b + i, "s.dat": b + i, "s.acc": b + "ю", "s.ins": b + "єю" if i == "ї" else b + "ею",
                  "p.nom": b + i, "p.gen": genpl, "p.dat": b + "ям", "p.ins": b + "ями", "p.loc": b + "ях"})
    else:
        husher = b[-1] in HUSHERS
        dat = b[:-1] + {"к": "ц", "г": "з", "х": "с"}.get(b[-1], b[-1]) + "і"
        pl = b + ("і" if husher else "и")
        o.update({"s.nom": w, "s.gen": pl, "s.dat": dat, "s.acc": b + "у", "s.ins": b + ("ею" if husher else "ою"),
                  "p.nom": pl, "p.gen": genpl, "p.dat": b + "ам", "p.ins": b + "ами", "p.loc": b + "ах"})
    return o


def verbs():
    """(prefix, slot → form, reflexive slot → form, count) for every verb with every prefix."""
    for line in VERBS.split("\n"):
        stem, cls, level, prefixes = line.split()
        base = conjugate(stem.replace("ʼ", "'"), cls)
        for p in prefixes.split(","):
            p = "" if p == "-" else p
            forms = {s: _join(p, f) for s, f in base.items()}
            yield p, forms, reflexive(forms), LEVEL[level] / (1 if p in ("", "за", "по") else 4)


def nouns():
    for line in NOUNS.split("\n"):
        w, cls, level = line.split()
        yield w, cls, decline(w, cls), LEVEL[level]


def adjectives():
    for line in ADJECTIVES.split("\n"):
        stem, level = line.split()
        yield adjective(stem), LEVEL[level]


RARE_SLOTS = ("part.", "conv", "ger", "imps", "imp1p")


# One slip away from words everybody uses all the time: not worth it.
TOO_CLOSE = set("хощу кащу пощу кіла апа апу бага пуша чать".split())


def words():
    """form → count"""
    out = {}

    def put(w, c):
        if len(w) < 3 or w in TOO_CLOSE:
            return
        out[w] = max(out.get(w, 0), round(c))

    for _, forms, back, c in verbs():
        for s, f in forms.items():
            if s.endswith(".b") and len(f) <= 4:  # кодь, мапь
                continue
            put(f, c / 4 if s.startswith(RARE_SLOTS) or s.endswith(".c") else c)
        for f in back.values():
            put(f, c / 6)
    for _, _, forms, c in nouns():
        for s, f in forms.items():
            put(f, c if s in ("0", "s.nom", "s.gen", "p.nom", "p.gen", "s.acc") else c / 2)
    for forms, c in adjectives():
        for f in forms.values():
            put(f, c / 2)
    return out


if __name__ == "__main__":
    for w, c in sorted(words().items()):
        print(w, c)
