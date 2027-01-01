"""
Science words that science.py would miss, and words it takes for science although they aren't.

Polish and Ukrainian: base words, with all their forms if the dictionary has them. "grafen=benzen": it doesn't, but
it's declined like benzen.
"""

EXTRA = {
    "en": """
        redox diol diols enol enols thiol thiols kaon kaons intermolecular intramolecular circumstellar gyromagnetic diffusivity virial
        geoinformatics magnetohydrodynamics pharmacodynamics pharmacokinetics terephthalate fumarate maleate autoignition comoving
        sodium potassium calcium magnesium aluminium zinc manganese chromium nickel cobalt vanadium titanium zirconium palladium
        platinum iridium osmium rhodium ruthenium cesium caesium rubidium lithium beryllium strontium barium helium neon argon krypton
        xenon radon fluorine chlorine bromine iodine nitrogen hydrogen sulfur sulphur phosphorus silicon boron germanium arsenic selenium
        tellurium antimony bismuth indium gallium thallium uranium thorium plutonium lanthanum cerium europium terbium holmium erbium
        thulium lutetium hafnium tantalum tungsten rhenium molybdenum niobium yttrium scandium
        polymer polymers catalyst catalysts entropy quark quarks photon photons ester esters chloroform enzyme enzymes
        molecule molecules isotope isotopes oxidation sulfate sulphate nitrate phosphate electron electrons proton protons
        neutron neutrons nucleus ion ions plasma chromosome chromosomes genome vector vectors matrix
                methan ethan propan butan pentan hexan heptan octan butyraldehyde propionaldehyde cyclohexanone carbocation carbocations
        carbanion carbanions heterocycle heterocycles heterocyclic aromaticity antiaromatic hybridization passivation nanosheet
        nanosheets nanofiber nanofibers nanotechnology nanomaterial nanomaterials biocompatible biocompatibility bioavailability
        bioavailable cytotoxic cytotoxicity biomarker biomarkers polarizability birefringence birefringent refractive anisotropy
        anisotropic isotropic isotropy viscosity viscoelastic vorticity laminar rheology rheological tribology pyrolysis
        gasification thermocouple thermocouples reagent reagents reductant oxidant oxidants redox equilibrium equilibria
        sievert sieverts becquerel becquerels kelvin pascal pascals millibar angstrom angstroms nanometer nanometers nanometre nanometres
        picometer micrometer micrometers micrometre femtosecond femtoseconds picosecond picoseconds nanosecond nanoseconds attosecond terahertz
        gigahertz megahertz kilohertz electronvolt electronvolts teraelectronvolt megaelectronvolt kilojoule kilojoules
        ultraviolet infrared technetium gadolinium fluorodeoxyglucose electroencephalography echocardiography exon exons intron
        introns codon codons allele alleles genotype genotypes phenotype phenotypes heterozygous homozygous
        ytterbium praseodymium neodymium dysprosium oganesson tennessine moscovium nihonium livermorium flerovium
        electrophile electrophilic nucleophilic diastereomer diastereomers diastereomeric chirality racemate racemic
        enantioselective stereoselective regioselective stereocenter conformer anomer epimer tautomer tautomerism mesomeric
        anthracene phenanthrene pyrrole imidazole pyrazole thiophene oxazole thiazole indole quinoline purine pyrimidine
        morpholine piperidine piperazine cyclohexane cyclopentadiene butadiene isoprene styrene acrylonitrile acrylate
        methacrylate caprolactam dichloromethane chlorobenzene nitrobenzene dimethylformamide dimethylsulfoxide
        polypropylene polycarbonate polyamide polyester polyurethane polyacrylamide polyvinyl polytetrafluoroethylene
        polyethylene terephthalate polycondensation polyaddition copolymerization crosslinking crosslinked thermoset
        thermoplastic elastomer elastomers oligomerization depolymerization plasticizer monomeric
        ether chromatography chromatogram chromatograph eluent eluate analyte precipitate precipitation decantation
        centrifugation filtrate recrystallization solubility solvation solvated hygroscopic exothermic endothermic
        exergonic endergonic adiabatic isothermal isobaric isochoric catalytic photocatalytic photocatalysis electrolysis
        electrolyte electrolytes electrode electrodes anode cathode galvanic electroplating overpotential voltammetry
        potentiometry coulometry colorimetry spectrophotometer spectrophotometry calorimeter calorimetry
        chelate chelation ligand ligands stoichiometric molarity molality titrant equimolar
        colloid colloids colloidal surfactant surfactants micelles aerosol hydrogel aerogel nanotubes nanowire nanowires
        nanocrystal nanocrystals nanocomposite nanocomposites nanostructure nanostructures graphene perovskite perovskites
        heterojunction dopant dopants doping bandgap semiconductor semiconductors photovoltaic photovoltaics
        thermoelectric piezoelectric piezoelectricity ferroelectric pyroelectric multiferroic metamaterial metamaterials
        phonon phonons magnon magnons plasmon plasmons plasmonic exciton excitons polariton polaritons polaron
        superconductor superconductors superconducting superfluid superfluidity ferromagnetic antiferromagnetic
        antiferromagnetism ferrimagnetic paramagnetic paramagnetism diamagnetic permittivity permeability susceptibility
        magnetization hysteresis demagnetization magnetoresistance
        eigenvalue eigenvalues eigenvector eigenvectors eigenstate eigenstates eigenfunction eigenfunctions wavefunction
        wavefunctions hamiltonian lagrangian spinor spinors tensor tensors bosonic fermionic baryon baryons meson mesons
        hadronic leptonic gluon gluons muon muons tau neutrino neutrinos antineutrino positron positrons antimatter antiproton
        quantization decoherence entanglement superposition qubit qubits tunneling renormalization
        relativistic spacetime geodesic geodesics gravitational lensing redshift blueshift exoplanet exoplanets quasar
        quasars pulsar pulsars magnetar magnetars supernova supernovae nebula nebulae protostar protoplanetary parsec
        parsecs perihelion aphelion ecliptic parallax heliopause chromosphere photosphere corona coronal
        permittivities inductor inductors inductance reactance transistor thermistor varistor photodiode photodiodes
        photomultiplier interferometer interferometry monochromator collimator collimated diffractometer diffractogram
        goniometer synchrotron cyclotron betatron linac accelerator magnetron klystron tokamak stellarator
        tomography tomographic tomogram sinogram radiography radiograph radiographic fluoroscopy mammography angiography
        scintigraphy scintillator scintillators scintillation dosimetry dosimeter dosimeters brachytherapy radiotherapy
        teletherapy radiosurgery radiobiology radiolysis radionuclide radionuclides radioisotope radioisotopes radiotracer
        tracer tracers radiopharmaceutical radiopharmaceuticals attenuation isocenter isodose kerma bremsstrahlung
        voxel voxels relaxometry elastography spectroscopic fluorophore fluorophores fluorescence phosphorescence
        luminescence photoluminescence cathodoluminescence chemiluminescence
        bijection bijective injective surjective surjection homeomorphism homeomorphic homomorphism isomorphism
        automorphism endomorphism diffeomorphism morphism functor functors manifold manifolds submanifold cohomology
        homology homotopy sheaf orthonormal orthogonal orthogonality diagonalizable diagonalization determinant
        nilpotent idempotent commutator commutative noncommutative associative distributive laplacian jacobian
        integrable differentiable differentiability antiderivative asymptotic asymptote convolution deconvolution
        quaternion quaternions stochastic ergodic covariance heteroscedasticity autocorrelation autoregressive
        transcriptome transcriptomes transcriptomics proteome proteomic proteomics metabolome metabolomics genomics
        epigenetic epigenetics epigenome methylation acetylation ubiquitination glycosylation
        apoptosis apoptotic autophagy necrosis mitochondria cytoplasm cytoplasmic cytosol cytoskeleton chlorophyll
        thylakoid stroma eukaryote eukaryotes eukaryotic prokaryote prokaryotes prokaryotic archaea
        endoplasmic reticulum vesicle vesicles endocytosis exocytosis phagocytosis pinocytosis
        nucleosome chromatin euchromatin heterochromatin telomere telomeres telomerase centromere
        plasmid plasmids vector bacteriophage bacteriophages electrophoresis centrifuge immunoassay microarray
        basalt gneiss schist gabbro rhyolite andesite peridotite dolomite stratigraphy lithosphere asthenosphere
        orogeny subduction tectonic tectonics magma igneous metamorphic sedimentary paleomagnetism isostasy
        """,
    "pl": """
        akrecja=atrakcja redoks=koks taon=foton kaon=foton pion=foton diol=fenol enol=fenol tiol=fenol biofizyka=fizyka geofizyka=fizyka astrofizyka
        biochemia geochemia=chemia fotochemia=chemia elektrochemia=chemia petrochemia=chemia mikroelektronika=elektronika biostatystyka=statystyka
        magnetohydrodynamika=dynamika farmakodynamika=dynamika farmakokinetyka=kinetyka zobojętnianie=gojenie bezwodnik=wodnik
        międzycząsteczkowy=nowy międzygwiazdowy=nowy protoplanetarny=planetarny jonizacyjny=okazyjny walencyjny=okazyjny wodorowy jonowy=nowy kowalencyjny=okazyjny
        metan etan propan butan pentan heksan heptan oktan nonan dekan benzen toluen fenol etanol metanol propanol butanol gliceryna
        glicerol etylen propylen acetylen amina amid anilina aldehyd keton tlenek chlorek bromek jodek fluorek siarczek siarczan
        siarczyn azotan azotyn węglan fosforan octan mrówczan szczawian cytrynian krzemian boran wodorotlenek nadtlenek dwutlenek
        ester nitryl formaldehyd sód potas wapń magnez glin cynk mangan chrom nikiel kobalt wanad tytan cyrkon pallad platyna iryd osm
        rod ruten cez rubid lit beryl stront bar hel neon argon krypton ksenon radon fluor chlor brom jod azot tlen wodór węgiel
        siarka fosfor krzem bor german arsen selen tellur antymon bizmut ołów cyna ind gal tal uran tor pluton ameryk kiur
        lantan cer europ terb holm erb tul lutet hafn tantal wolfram ren molibden niob itr skand
        cząsteczka molekuła enzym izotop jon elektron proton neutron plazma chromosom foton kwark entropia polimer katalizator
        cykloheksanon=aceton karbokation=kation karboanion=anion aromatyczność=ważność hybrydyzacja pasywacja=kwalifikacja biozgodność=zgodność
        biokompatybilny=kompatybilny biokompatybilność=kompatybilność biodostępność=dostępność cytotoksyczność=toksyczność
        cytotoksyczny=toksyczny polaryzowalność=ważność dwójłomność=ułomność anizotropia anizotropowy=zdrowy izotropowy=zdrowy izotropia lepkość
        lepkosprężysty=sprężysty wirowość=nowość laminarny reologia reologiczny trybologia piroliza zgazowanie zgazowywanie termopara=para odczynnik
        reduktor utleniacz utlenianie redukcja stężenie molowy=nowy mol równowaga siwert=koncert bekerel=hotel kelwin paskal angstrem=problem nanometr
        pikometr=nanometr mikrometr femtosekunda=sekunda pikosekunda=sekunda nanosekunda=sekunda attosekunda=sekunda teraherc=herc gigaherc megaherc kiloherc
        elektronowolt kilodżul=dżul nadfiolet ultrafiolet podczerwień technet gadolin fluorodeoksyglukoza=glukoza echokardiografia
        elektroencefalografia allel genotyp fenotyp heterozygotyczny homozygotyczny nanotechnologia=technologia nanowłókno=włókno nanopłytka=płytka
        iterb prazeodym neodym dysproz biomarker=marker
        elektroujemność elektrofil=nukleofil elektrofilowy nukleofilowy enancjomer=izomer diastereomer=izomer racemat=temat
        racemiczny chiralność chiralny stereoizomer=izomer konformer=izomer anomer=izomer epimer=izomer tautomer=izomer tautomeria
        antracen=naftalen fenantren=naftalen pirol imidazol tiofen=benzen furan=metan indol chinolina puryna pirymidyna
        tetrahydrofuran=metan acetonitryl=nitryl dichlorometan=metan trichlorometan=metan tetrachlorometan=metan
        dimetyloformamid=amid dimetylosulfotlenek=tlenek cykloheksan=heksan butadien=benzen izopren=benzen styren akrylonitryl
        akrylan=octan metakrylan=octan kaprolaktam=amid nitrobenzen=benzen chlorobenzen=benzen
        polipropylen poliwęglan=węglan poliamid poliester poliuretan poliakrylamid=amid politetrafluoroetylen=etylen
        polikondensacja=kondensacja poliaddycja=addycja kopolimeryzacja=polimeryzacja sieciowanie usieciowany=znany termoplast
        termoplastyczny duroplast elastomer plastyfikator depolimeryzacja
        keton eter estryfikacja=kwalifikacja transestryfikacja=kwalifikacja zmydlanie hydroliza miareczkowanie osad przesącz=deszcz
        sączenie odwirowanie dekantacja krystalizacja rekrystalizacja rozpuszczalność rozpuszczalnik solwatacja higroskopijny
        egzotermiczny endotermiczny egzoergiczny=energiczny adiabatyczny izotermiczny izobaryczny izochoryczny katalityczny
        fotokatalityczny=katalityczny fotokataliza=kataliza fotokatalizator=katalizator elektroliza elektrolit elektroda anoda katoda galwaniczny
        nadpotencjał=potencjał woltamperometria=geometria potencjometria konduktometria kolorymetria spektrofotometr spektrofotometria
        kalorymetr kalorymetria chelat ligand stechiometria stechiometryczny molowość=nowość molalny chromatografia chromatogram chromatograf eluent
        analit=elektrolit koloid koloidalny surfaktant=mutant micela=komórka hydrożel=żel aerożel=żel aerozol nanorurka=rurka nanodrut=drut
        nanocząstka=cząstka nanokryształ=kryształ nanokompozyt=kompozyt nanostruktura=struktura nanomateriał=materiał grafen=benzen
        perowskit=granit zeolit półprzewodnik półprzewodnikowy domieszka domieszkowanie heterozłącze=złącze fotowoltaika=etyka
        fotowoltaiczny termoelektryczny piezoelektryczny piezoelektryk ferroelektryk ferroelektryczny metamateriał=materiał
        fonon=foton magnon=foton plazmon=foton polaryton=foton polaron=foton ekscyton=foton nadprzewodnictwo nadprzewodnik nadprzewodzący=gorący nadciekłość
        ferromagnetyk ferromagnetyczny antyferromagnetyczny=magnetyczny antyferromagnetyk=ferromagnetyk paramagnetyczny paramagnetyk diamagnetyczny
        diamagnetyk przenikalność podatność namagnesowanie histereza magnetyzacja koercja
        hamiltonian=organ lagranżjan=organ spinor=tensor tensor tensorowy bozon=foton fermion=foton barion mezon hadron lepton gluon=foton mion=jon neutrino
        antyneutrino pozyton antymateria antyproton kwantowanie dekoherencja=koherencja splątanie superpozycja kubit=bit tunelowanie
        renormalizacja=normalizacja relatywistyczny czasoprzestrzeń grawitacyjny soczewkowanie egzoplaneta=planeta kwazar pulsar magnetar=pulsar
        supernowa mgławica protogwiazda=gwiazda parsek peryhelium aphelium ekliptyka paralaksa chromosfera fotosfera korona
        cewka indukcyjność pojemność impedancja=tendencja reaktancja=tendencja rezystancja admitancja=tendencja tranzystor termistor fotodioda
        fotopowielacz interferometr interferometria monochromator kolimator dyfraktometr=interferometr dyfraktogram=diagram goniometr
        synchrotron cyklotron betatron magnetron tokamak akcelerator
        tomografia tomograf tomogram=diagram tomograficzny radiografia rentgenografia rentgenogram fluoroskopia mammografia angiografia
        scyntygrafia scyntylator=akumulator scyntylacja dozymetria dozymetr brachyterapia radioterapia radiochirurgia=chirurgia radiobiologia radioliza=hydroliza
        radionuklid=nuklid radioizotop radiofarmaceutyk=farmaceutyk znacznik tłumienie izodoza=doza woksel=piksel elastografia=tomografia
        fluorofor=semafor fluorescencja fosforescencja luminescencja fotoluminescencja=luminescencja chemiluminescencja
        bijekcja=iniekcja iniekcja surjekcja=iniekcja homeomorfizm homomorfizm izomorfizm automorfizm endomorfizm=izomorfizm dyfeomorfizm=izomorfizm
        funktor rozmaitość kohomologia=homologia homologia homotopia ortonormalny=normalny ortogonalny wyznacznik macierz diagonalizacja=normalizacja
        nilpotentny przemienność przemienny laplasjan=organ jakobian=organ całkowalny różniczkowalny różniczkowanie całkowanie asymptota
        asymptotyczny splot kwaternion=milion stochastyczny ergodyczny kowariancja=wariancja wariancja autokorelacja=korelacja
        wektor wektorowy skalar skalarny pochodna różniczka całka
        transkryptom=genom proteom=genom proteomika=genetyka metabolom=genom genomika=genetyka genom epigenetyka=genetyka epigenetyczny=genetyczny metylacja acetylacja
        glikozylacja=kwalifikacja apoptoza=mitoza autofagia nekroza mejoza mitoza cytozol=aerozol cytoplazma cytoszkielet=szkielet eukariont prokariont=eukariont
        endocytoza=fagocytoza egzocytoza=fagocytoza fagocytoza nukleosom=rybosom chromatyna telomer=izomer telomeraza=polimeraza centromer=izomer plazmid bakteriofag
        elektroforeza wirówka egzon ekson intron kodon
        bazalt gnejs gabro ryolit andezyt perydotyt dolomit stratygrafia litosfera astenosfera orogeneza subdukcja tektonika
        tektoniczny magma magmowy metamorficzny osadowy
        """,
    "uk": """
        редокс ковалентний міжмолекулярний=молекулярний тіол=фенол діол=фенол єнол=фенол біофізика=фізика геофізика=фізика астрофізика
        біохімія геохімія фотохімія електрохімія
        метан етан пропан бутан пентан гексан гептан октан бензол бензен толуол фенол етанол метанол пропанол бутанол гліцерин
        гліцерол=фенол етилен пропілен ацетилен амін амід анілін альдегід кетон оксид діоксид хлорид бромід йодид фторид сульфід сульфат
        сульфіт нітрат нітрит карбонат фосфат ацетат форміат оксалат цитрат силікат борат гідроксид пероксид нітрил формальдегід
        натрій калій кальцій магній алюміній цинк марганець хром нікель кобальт ванадій титан цирконій паладій платина іридій осмій
        родій рутеній цезій рубідій літій берилій стронцій барій гелій неон аргон криптон ксенон радон фтор хлор бром йод азот кисень
        водень вуглець сірка фосфор кремній бор германій арсен арсен селен телур сурма вісмут свинець олово індій галій талій уран
        торій плутоній лантан церій європій тербій гольмій ербій тулій лютецій гафній тантал вольфрам реній молібден ніобій ітрій скандій
        молекула ензим фермент ізотоп іон електрон протон нейтрон плазма хромосома фотон ентропія полімер каталізатор
        карбокатіон карбаніон=аніон ароматичність гібридизація пасивація біосумісність=сумісність біосумісний=сумісний біодоступність=доступність
        цитотоксичність цитотоксичний поляризовність анізотропія анізотропний ізотропний в'язкість в'язкопружний завихреність ламінарний реологія
        реологічний трибологія піроліз газифікація термопара реактив реагент відновник окисник окиснення відновлення рівновага
        зіверт=концерт бекерель кельвін паскаль ангстрем нанометр пікометр=нанометр мікрометр фемтосекунда пікосекунда наносекунда
        аттосекунда=секунда терагерц=мегагерц гігагерц мегагерц кілогерц електронвольт кілоджоуль ультрафіолет інфрачервоний технецій
        гадоліній фтордезоксиглюкоза=глюкоза ехокардіографія електроенцефалографія алель генотип фенотип гетерозиготний гомозиготний
        нанотехнологія наноматеріал нановолокно=волокно ітербій празеодим неодим диспрозій біомаркер
        електронегативність електрофіл електрофільний нуклеофільний енантіомер діастереомер рацемат рацемічний хіральність хіральний
        стереоізомер конформер=ізомер аномер=ізомер епімер=ізомер таутомер таутомерія антрацен фенантрен пірол імідазол тіофен фуран індол
        хінолін пурин піримідин тетрагідрофуран ацетонітрил дихлорометан=метан дихлорметан трихлорометан=метан тетрахлорметан
        диметилформамід диметилсульфоксид циклогексан бутадієн ізопрен стирол стирен=бензен акрилонітрил акрилат метакрилат
        капролактам нітробензол нітробензен=бензен хлорбензол толуен=бензен ксилен ксилол бензен
        поліпропілен полістирен=бензен полікарбонат поліамід поліестер поліуретан поліакриламід політетрафторетилен=етилен поліконденсація
        кополімеризація термопласт термопластичний еластомер пластифікатор деполімеризація
        кетон естер етер естерифікація=кваліфікація етерифікація омилення гідроліз титрування осад фільтрат фільтрування декантація
        центрифугування кристалізація перекристалізація розчинність розчинник сольватація гігроскопічний екзотермічний
        ендотермічний адіабатичний ізотермічний ізобарний ізохорний каталітичний фотокаталітичний фотокаталіз=каталіз фотокаталізатор
        електроліз електроліт електрод анод катод гальванічний вольтамперометрія потенціометрія кондуктометрія колориметрія
        спектрофотометр спектрофотометрія калориметр калориметрія хелат ліганд стехіометричний молярність моляльність хроматографія хроматограма
        хроматограф елюент аналіт=електроліт колоїд колоїдний міцела гідрогель аерогель аерозоль нанотрубка нанодріт=дріт
        наночастинка нанокристал нанокомпозит наноструктура наноматеріал графен перовськіт цеоліт напівпровідник
        напівпровідниковий легування гетероперехід фотовольтаїка термоелектричний п'єзоелектричний п'єзоелектрик
        сегнетоелектрик метаматеріал фонон магнон плазмон поляритон=фотон полярон екситон надпровідність надпровідник надпровідний
        надплинність феромагнетик феромагнітний антиферомагнітний антиферомагнетик парамагнітний парамагнетик діамагнітний
        діамагнетик намагніченість гістерезис коерцитивний гамільтоніан лагранжіан спінор тензор тензорний бозон ферміон баріон
        мезон адрон лептон глюон кварк мюон нейтрино антинейтрино позитрон антиматерія антипротон квантування
        декогеренція=конференція суперпозиція кубіт тунелювання перенормування релятивістський релятивістичний гравітаційний
        екзопланета квазар пульсар магнетар=пульсар туманність протозоря=зоря парсек перигелій афелій екліптика паралакс хромосфера
        фотосфера індуктивність ємність імпеданс реактанс транзистор термістор фотодіод фотопомножувач інтерферометр
        інтерферометрія монохроматор коліматор дифрактометр дифрактограма гоніометр синхротрон циклотрон бетатрон магнетрон
        токамак томографія томограф томограма томографічний рентгенографія рентгенограма флюороскопія мамографія ангіографія
        сцинтиграфія сцинтилятор сцинтиляція дозиметрія дозиметр брахітерапія радіотерапія радіохірургія радіобіологія радіоліз
        радіонуклід радіоізотоп радіофармпрепарат ізодоза воксель=піксель еластографія флуорофор=семафор флуоресценція фосфоресценція
        люмінесценція фотолюмінесценція хемілюмінесценція
        бієкція ін'єкція сюр'єкція=ін'єкція гомеоморфізм гомоморфізм ізоморфізм автоморфізм ендоморфізм дифеоморфізм функтор многовид когомологія гомологія
        гомотопія ортонормований ортогональний визначник матриця діагоналізація нільпотентний комутативний лапласіан якобіан
        інтегровний диференційовний диференціювання інтегрування асимптота асимптотичний згортка кватерніон стохастичний
        ергодичний коваріація дисперсія автокореляція вектор скаляр похідна диференціал інтеграл
        транскриптом=геном протеом=геном протеоміка метаболом=геном геноміка геном епігенетика епігенетичний метилювання ацетилювання
        глікозилювання фосфорилювання апоптоз автофагія некроз мейоз мітоз цитозоль цитоплазма цитоскелет еукаріот прокаріот
        ендоцитоз екзоцитоз фагоцитоз нуклеосома хроматин теломера=камера теломераза центромера плазміда бактеріофаг електрофорез
        центрифуга екзон інтрон кодон базальт гнейс габро ріоліт андезит перидотит доломіт стратиграфія літосфера астеносфера
        орогенез субдукція тектоніка тектонічний магма магматичний метаморфічний осадовий
        """,
}

NOT = {
    "en": "",
    "pl": "",
    "uk": "",
}
