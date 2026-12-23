/*
 * Copyright (C) 2026 Eugeniusz Gienek
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.util.HashMap;
import java.util.Map;

/**
 * Swear words. You can always type them, and they're never corrected, but the keyboard only offers
 * them if you ask for it in the settings. Hateful names for people aren't offered at all.
 *
 * Entries are beginnings of words. A trailing "$" means that nothing may follow, a leading "*" that
 * anything may come before, and "!" makes an exception.
 */
final class Rude {
    private static final Map<String, String[]> SWEARING = new HashMap<>();
    private static final Map<String, String[]> HATE = new HashMap<>();

    static {
        add("en",
                "*fuck shit bullshit horseshit chickenshit dipshit batshit apeshit *cunt !scunthorpe *bitch whore slut "
                + "cock$ cocks$ cocksuck dick$ dicks$ dickhead piss !pissoir !pissar ass$ asses$ asshole jackass dumbass "
                + "badass wiseass smartass arse$ arses$ arsed$ arsehole arsewipe smartarse wank$ wanke !wankel wanki wanks$ "
                + "twat bollock tits$ titties$ titty$ cum$ cummed$ blowjob pussy$ pussies$ prick$ pricks$ porn$ porno$ "
                + "pornos$ pornstar",
                "nigga$ niggas$ niggaz$ nigger fag$ fags$ faggot kike$ kikes$ spic$ spics$ tranny$ trannies$ retard$ "
                + "retards$ gook$ gooks$ wetback chink$ chinks$");
        add("pl",
                "*kurw chuj huj *wychuj *pierdol *pierdal *jeb cip !ciph pizd *wypizd *spizd *rozpizd dziwk suka$ suki$ "
                + "suko$ sukę$ suką$ suk$ sukinsyn dup$ dupa$ dupy$ dupę$ dupie$ dupą$ dupo dupek$ dupk dupsk dupiat *gówn "
                + "sra zasra obsra obesra wysra nasra !nasrall posra zesra przesra osra ruchać$ ruchał wyruch poruch zaruch "
                + "zruch cwel porno$ pornos pornol",
                "ciota$ cioty$ ciotę$ cioto$ ciot$ ciotowat pedale$ pedalsk pedzi$ czarnuch żydek$ ciapat");
        add("uk",
                "хуй хуя$ хуї хую$ хуєв хуєн хуєм$ хуєс нахуй нахуя похуй похуї дохуя дохуїщ ніхуя охує охуї прихуї *пизд "
                + "*пізд їба !їбаг їбу їбе їбл заїб наїба !наїбах$ !наїбам наїбе$ наїбеш$ наїбут виїб уїб від'їб доїб розїб "
                + "роз'їб поїб проїб підїб під'їб єба єбу єбл заєб йоба довбойоб бляд блять курва$ курви$ курву$ курво "
                + "!курвоз курві$ курвам курвах курв$ скурв срак сраці$ сран срати$ сру$ сере$ серуть$ гандон нахрін$ "
                + "засран засер$ насра !насрал$ !насралл обісра обісер висра посра гівн жопа$ жопи$ жопу$ жопі$ жопою$ жоп$ "
                + "жопам жопах жопк жопо хер$ хера$ херу$ хери$ хером$ херов херн херен хєр хрєн нахер нахєр похер похєр "
                + "мудак мудил залупа$ залупи$ залупу$ шлюх дроч сука$ суки$ суко$ суку$ сучара лайно$ лайна$ лайном$ дупа$ "
                + "дупи$ дупу$ дупі$ дупою$ пердіт перднув пердун трахат трахай трахав трахал трахає трахаю трахан трахн "
                + "оттрах відтрах потрах перетрах порнух порно$",
                "підар підорас підор$ підори$ підорів$ педик$ педики$ педиків$ педика$ ніґер ніггер жидяр чорножоп чурка$ "
                + "чурки$ хач$ хачі$ кацап русня$ русні$ русню$ руснею$ русняв");
        add("de",
                "scheiß scheiss *beschiss *beschiß *ficke *fickt fick$ ficks$ *gefickt verfick arschloch arschlöch arsch$ "
                + "ärsche$ arschg arschk verarsch fotze wichs gewichst hure$ huren hurens nutte schlampe piss$ pisse pisst$ "
                + "*verpiss titten$ möse$ mösen$ kacke$ kacken$ pimmel$ schwanzlut bumsen$",
                "schwuchtel kanake neger$ negers$ negern$ negerin nigger zigeunerp missgeburt spast$ schlitzaug tunte$ "
                + "tunten$ untermensch spasti$ spastis$");
        add("fr",
                "merde merdi merdeu emmerd démerd putain pute$ putes$ connard connass conne$ connes$ con$ cons$ couille "
                + "encul bite$ bites$ salope salopard salaud foutre$ foutu$ foutue$ niqu nique branleu branler$ branle$ "
                + "chier$ chie$ chiant chiée chiass pouffias enfoiré bordel$ cul$ culs$ suceu trouduc",
                "pédé$ pédés$ pd$ nègre$ nègres$ négro bougnoul youpin gouine$ gouines$ tapette$ tarlouz tafiole "
                + "bamboula$ chinetoque");
        add("es",
                "mierd puto$ putos$ putad putit hijoput hijaput joder jodid jode$ jodas$ jodan jodí jodió jodiendo coño "
                + "cabrón cabron gilipoll polla$ pollas$ follar folla$ follas$ follad folland follam culo$ culos$ cojon "
                + "cojón cojones acojon pendej chingad chingar chinga$ chingue verga$ vergas$ carajo$ mamada$ mamadas$ "
                + "zorra$ zorras$ cagada$ cagar$ pelotud cagón puta$ putas$ hideputa",
                "maricon maricón marica$ maricas$ negrata sudaca bollera$ bolleras$ moraco panchito$ panchitos$");
        add("pt",
                "merda puta$ putas$ putaria putinha caralh foda$ fodas$ foder fode$ fodem$ fodeu fodi fodendo fodass "
                + "porra$ porras$ cona$ conas$ cu$ cus$ cuzão buceta boceta piroca punhet arrombad cabrão cabrões bosta$ "
                + "bostas$ cagar$ cagad *filhadaput filho-da xoxota xereca",
                "viado$ viados$ viadinho paneleiro bichona$ sapatão$ traveco$ traveca$ boiola$ boiolas$");
        add("it",
                "merda$ merde$ merdos cazz incazz stronz puttan troia$ troie$ vaffa$ vaffancul affancul fancul culo$ "
                + "culi$ inculat inculare$ rottinculo coglion figa$ fighe$ fica$ minchi fottut fotter fotti$ fotte$ mignott "
                + "zoccola$ zoccole$ pompino$ pompini$ sborr segaiol scopare$ pisciar pisciat !cazzuol !cazzott scazzat",
                "frocio$ froci$ finocchio$ ricchion culattone negro$ negri$ negra$ negre$ terrone$ terroni$ zingaraccio");
        add("nl",
                "kut$ kutten$ kutwij kutzooi kutkl klote$ klootza kloten$ lul$ lullen$ lullo neuk$ neuke neukt geneukt "
                + "hoer$ hoeren$ hoerenz hoertje slet$ sletten$ teringl kankerl klerelij godver gvd$ schijt$ pik$ pikken$ "
                + "reet$ rukker trut$ trutten$ eikel$ eikels$ kak$ kakken$ pijpen$",
                "flikker$ flikkers$ neger$ negers$ negerin nikker mongool$ mongolen$ roetmop spleetoog kutmarok");
        add("cs",
                "*kurv kunda$ kundo$ kundy$ píč pič$ piča pičo piču pičus zmrd *zmrd mrdat mrdá mrdn$ omrd vymrd *jeba "
                + "*jebe *jebn šukat šuká$ šukal šukej ošuk hovno hovna$ hovně hoven$ hovnem posral posrat posran nasrat "
                + "nasral nasran vysral vysrat srát$ sral$ seru$ sere$ sereš$ sráč sračk zasran prdel hajzl čurák čůrák "
                + "curák chuj$ chuja$ děvk kokot prcat vyprcan šoust",
                "buzerant buzna$ buzny$ buzík teplouš negr$ negři$ negra$ negrů$ negři cikáň$ rákosník žíďák");
        add("sk",
                "*kurv piča$ piče$ piču$ pičo$ piči$ pičus kokot *jeba *jebe *jebn mrdať zmrd hovno hovná$ hovien$ hovna$ "
                + "posrat posral posrať nasrat nasrať nasral vysral vysrať srať$ sral$ seriem$ serie$ sračk srač zasran "
                + "riť$ riti$ rit$ riťou prdel čurák chuj$ šukať šuká$ šoust hajzl",
                "buzerant buzna$ buzny$ buzik teplos$ teplouš negr$ negri$ negra$ negrov$");
        add("sv",
                "fitta$ fittan$ fittor$ fittj kuk$ kuken$ kukar$ kukarna$ knull jävla$ jävel$ jävlar$ jävlig jäveln$ "
                + "hora$ horor$ horan$ horung horunge röv$ röven$ rövhål arsle$ arslen$ runka$ runkar$ runk$ subba$ subban$ "
                + "slyna$ skit$ skiten$ skita$ pissa$ piss$ fan$ helvete$",
                "bög$ bögar$ bögen$ bögj neger$ negrer$ negern$ blatte$ blattar$ svartskall zigenarp cp-skad");
        add("da",
                "fisse$ fissen$ fisser$ kusse$ kussen$ pik$ pikken$ pikke$ knep$ kneppe kneppet knepper luder$ luderet$ "
                + "ludere$ røv$ røven$ røvhul pis$ pisse$ skid$ skide$ lort$ lorte lortet$ fanden$ fandeme$ sgu$ helvede$ "
                + "kraftedeme$ kælling",
                "neger$ negre$ negeren$ perker$ perkere$ perkeren$ bøssekarl");
        add("nb",
                "fitte$ fitta$ fitter$ fittetr kuk$ kuken$ kuker$ pikk$ pikken$ pikker$ pule$ puler$ pulte$ knull hore$ "
                + "horer$ hora$ horeung ræv$ ræva$ rævhøl rasshøl rasshull jævla$ jævel$ jævlig jævler$ faen$ faens$ "
                + "fanden$ helvete$ dritt$ dritten$ drite$ drittsekk piss$ pisse$ pikkhue",
                "neger$ negre$ negeren$ negrer$ svarting$ svartinger$ homse$ pakkis$ pakkiser$");
        add("fi",
                "vittu vitu$ vitun$ vitut$ vituiksi$ vituttaa vituttava perkele$ perkeleen$ perkelee saatana saatanan "
                + "paska kyrpä kyrvä kyrvä$ kulli$ kullin$ kullia$ mulkku mulku huora huoria$ pillu perse$ perseen perseet$ "
                + "persee perseel persettä$ nussi nussia nussit runkkar runkka runkku$ jumalauta$ helvetti$ helvetin$ kusi$ "
                + "kusipää kusipä vituil",
                "neekeri neekere hintti$ hintit$ homottel ryssä$ ryssät$ ryssän$ mutakuono mutiainen");
        add("hu",
                "kurva kurvá *kurvára bazdmeg bassz baszd baszik$ basz$ baszó baszott baszni *megbasz *kibasz *elbasz "
                + "*szétbasz *lebasz *felbasz *átbasz !*baszk fasz$ faszt$ faszo faszs faszk faszf pina$ pinát$ pinája "
                + "picsa$ picsá picsáb geci$ gecik$ geciz gecis$ szar$ szart$ szarok szaros szarik szarás szarni leszar "
                + "beszar szarház seggfej segg$ segge$ seggét$ seggem segged seggbe seggé kúrni köcsög ribanc lófasz",
                "buzi$ buzik$ buzer buzis nigger néger$ négerek$ cigányozás mocskoscigány");
        add("ro",
                "pula$ pulă$ pulii$ pule$ puli$ pulică pizd fut$ fute$ futu$ futut futem$ futeți$ futai futui futu-te "
                + "muie$ muist căcat cacat$ căcăcios curvă curva$ curve$ curvei$ curvar cur$ curul$ curu$ curului$ labag "
                + "sugi$ bulangi$ dracu$ dracului$ rahat$ coaie$ coaiele$",
                "poponar bulangiu jidan bozgor");
        add("hr",
                "*kurac *kurca$ *kurcu$ *kurcem$ *kurčev kurč *kurci$ *pičk pička *pizd *jeba *jebe *jebi *jebo *jebn "
                + "*govn sranj srat$ srati$ serem$ sereš$ sere$ seri$ usra posra nasra zasra šupak šupci$ šupč šupk kurv "
                + "drolj drkat drkan drkadž drka$ guzic dupe$ dupet$ sisa$ sise$ kučk popišan !posram !zasram !*trijeb "
                + "!*hljeb",
                "peder$ pedera$ pederi$ pederč pederu$ šiptar ćifut crnčug balija$ balije$ ciganč");
        add("sl",
                "kurc kurec$ kurčev *pizd *jeba *jebe *jebi *jebem *jebal kurb$ kurba kurbe$ kurbi fuk$ fuka fukat drek$ "
                + "dreka$ drekač sranj srat$ srati$ serje$ serjem$ serješ$ posra usra zasra nasra rit$ riti$ ritjo prdec$ "
                + "prasic prasec$ joške$ zajeb !zasram !*njeb",
                "peder$ pedra$ pedri$ pederč pedru$ čefur čefurj zamorc");
        add("bg",
                "путка путки$ путко$ путкa хуй$ хуя$ хуйове хуйов хуева хуеве кур$ кура$ курове$ курът$ курец$ курва "
                + "курви$ курвенс еба$ ебе$ ебеш$ ебем$ ебах ебал ебан ебат ебаси ебаш ебив ебливо *наеб *заеб *прееб *изеб "
                + "*разеб *доеб *отеб гъз$ гъза$ гъзове$ гъзар лайна$ лайно$ лайнар лайнен пикня$ пикаеш$ пичка$ пички$ "
                + "копеле$ копелета$ минет$ педераси$ шибан насра$ сера$ сере$",
                "педераст негър$ негри$ чифут");
        add("el",
                "μαλάκα$ μαλάκας$ μαλάκες$ μαλάκω μαλακισμ μαλακία$ μαλακίες$ μαλακιζ μαλακιστ γαμώ$ γαμώτο$ γαμιέ γαμιό "
                + "γαμημέν γαμήσ γαμάς$ γαμάει$ γαμάνε$ γάμα$ γαμάω$ γαμηθ γάμησ σκατά$ σκατό$ σκατων σκατο πουτάν "
                + "πουτανάκι πουτσ πούτσ μουνί$ μουνιά$ μουνιού$ μουνόπαν κώλο$ κώλος$ κώλου$ κωλο κωλαράκι κωλο αρχίδ "
                + "αρχιδ καριόλ καριολ χέσε$ χέσ χεσμέν χέζ ψωλή$ ψωλή τσιμπούκ !αρχιδού !πουτσίνι",
                "πούστη πούστ πουστ πουστ αράπη$ αράπης$ αράπηδ γύφτουλ τσιγγανά");
        add("et",
                "munn$ munni$ munnid$ munnis munnip perse$ perses$ persse persest$ perset$ vitt$ vitus$ vitupea lits$ "
                + "litsi$ litsid$ litsak sitt$ sita$ sitap sitta$ situ$ sitane kurat$ kuradi hoor$ hoora$ hoorad$ keppi$ "
                + "keppis keppim keppida türa tõbras$ raisk$ raisa$ nikku nikkuda$ pask$ paska$ kusi$",
                "neeger$ neegri neegrid$ pede$ peded$ pederast tibla$ tiblad$");
        add("lt",
                "kurva kurvos$ kurvą$ kurvų$ šūd šūda bybis$ bybį$ bybi byb pyzd pizd piska nusipis pisa$ pisti$ pistis "
                + "krušt išsikruš subinė subinę subinės šikna šiknos$ šikną$ šikn šiknius dulkin blet$ blemba bliad kekš$ "
                + "kekšė kekšės$ kekšę$ kalė$ myžt",
                "pederast pyderas negras$ negrai$ negro$ čiurka žydelk");
        add("lv",
                "mauka$ maukas$ mauku$ maukai mauciņ pizd pimpis$ pimpi$ pimpja pimpj dirsa$ dirsā$ dirsu$ dirst$ "
                + "dirsties pakaļa$ sūds$ sūda$ sūdi$ sūdu$ sūdīg sūdab kuce$ kuces$ pist$ pistie pisies pisās piso stulbkā "
                + "drāž$ mīzt bļaģ bļa$",
                "pidar pediņ pederast nēģer melnīš čigānel žīdel");
        add("ca",
                "merda$ merdes$ merdós puta$ putes$ puto$ putot putad collons colló$ follar follat fotre$ fot$ foti$ "
                + "fotut cabró cabron cony$ conys$ polla$ polles$ gilipoll cul$ culs$ cagar$ cagat cagad cagada cardar$",
                "maricó maricon marica$ marieta$ negrot sudaca bollera$");
        add("gl",
                "merda$ merdas$ merdent puta$ putas$ puto$ putada carall collóns collón cona$ conas$ cabrón cabron foder$ "
                + "fode$ fodid fodas$ foda$ cu$ cus$ cagar$ cagad picha$",
                "maricón maricon marica$ negrat");
        add("is",
                "fokk fokking helvítis$ andskotans$ kunta$ kuntu$ kuntan píka$ píku$ píkan$ píkur$ tussa$ tussu$ hóra$ "
                + "hóru$ hórur$ hóran$ hórus rassgat rassga skítur$ skít$ skíta typpi$ typpið$ ríða$ drullu$ drullusokk "
                + "mella$ mellu$ mellur$",
                "negri$ negrar$ negra$ kynvill hommatitt");
        add("tr",
                "sik$ siki$ sikini$ sikti$ siktir siktim siktiğim siktiğ sikeyim sikey sikey sikerim$ siker$ sikerler "
                + "sikerim sikeceğ sikik sikiş sikme sikim$ sikimi$ sikici amk$ amq$ amına$ amını$ amcı amcık aminak amınak "
                + "orospu piç$ piçi$ piçin piçle piçler yarrak yarrağ yarak$ yarağı göt$ götü$ götün götler götlek götver "
                + "götveren kahpe kaltak$ kaltağ taşak taşağ taşşak pezeven sıçt sıçar sıçay sıçm sıçıy bok$ boku$ boktan$ "
                + "bokum bokun gavat$ gavatl yavşak yavşağ sürtük",
                "ibne$ ibneler ibneni ibney ibnel gavur$ kıro$ kırolar");
        SWEARING.put("sr", SWEARING.get("hr"));
        HATE.put("sr", HATE.get("hr"));
    }

    private static void add(final String lang, final String swearing, final String hate) {
        // everybody swears in English
        SWEARING.put(lang, ("en".equals(lang) ? swearing : swearing + " fuck motherfuck shit$ bullshit$").split(" "));
        HATE.put(lang, hate.split(" "));
    }

    private Rude() {
    }

    static boolean isRude(final String lower, final String lang) {
        return matches(latin(lower, lang), SWEARING.get(lang));
    }

    static boolean isHateful(final String lower, final String lang) {
        return matches(latin(lower, lang), HATE.get(lang));
    }

    /** Serbian has two alphabets, letter by letter the same. */
    private static String latin(final String word, final String lang) {
        if (!"sr".equals(lang) || word.isEmpty() || word.charAt(0) < 0x400) return word;
        final StringBuilder sb = new StringBuilder();
        for (char c : word.toCharArray()) {
            final int at = "абвгдђежзијклљмнњопрстћуфхцчџш".indexOf(c);
            sb.append(at < 0 ? String.valueOf(c) : SERBIAN[at]);
        }
        return sb.toString();
    }

    private static final String[] SERBIAN = ("a b v g d đ e ž z i j k l lj m n nj o p r s t ć u f h c č dž š").split(" ");

    private static boolean matches(final String word, final String[] list) {
        if (list == null) return false;
        boolean found = false;
        for (String entry : list) {
            final boolean exception = entry.charAt(0) == '!';
            if (exception ? !found : found) continue;
            final boolean anywhere = entry.charAt(exception ? 1 : 0) == '*';
            final int from = (exception ? 1 : 0) + (anywhere ? 1 : 0);
            final boolean whole = entry.charAt(entry.length() - 1) == '$';
            final int length = entry.length() - from - (whole ? 1 : 0);
            boolean fits = false;
            for (int at = 0; at + length <= word.length() && !fits; at++) {
                if (!anywhere && at > 0) break;
                fits = word.regionMatches(at, entry, from, length) && (!whole || at + length == word.length());
            }
            if (fits) found = !exception;
        }
        return found;
    }
}
