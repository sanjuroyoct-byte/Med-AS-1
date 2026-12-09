package com.example.domain.checklist

enum class ChecklistPriority(val badgeText: String, val label: String, val isHighPriority: Boolean) {
    MOST_REPEATED("[5]", "Most repeated", true),
    LESS_COMMON("[3]", "Less common", false),
    HAS_SCOPE("[1]", "Has scope", false),
    MINOR_TOPIC("[-]", "Minor topic (read fully)", false)
}

enum class ChecklistQuestionType(val code: String, val fullLabel: String) {
    LAQ("LAQ", "Long Answer Question"),
    SAQ("SAQ", "Short Answer Question"),
    VSAQ("VSAQ", "Very Short Answer Question")
}

data class ChecklistQuestionItem(
    val id: String,
    val subjectId: String,
    val subtopicId: String,
    val type: ChecklistQuestionType,
    val priority: ChecklistPriority,
    val text: String,
    val orderIndex: Int
)

data class ChecklistSubtopic(
    val id: String,
    val subjectId: String,
    val code: String,
    val title: String,
    val note: String? = null,
    val questions: List<ChecklistQuestionItem>
)

data class ChecklistSubject(
    val id: String,
    val number: Int,
    val shortTitle: String,
    val title: String,
    val subtopics: List<ChecklistSubtopic>
) {
    val allQuestions: List<ChecklistQuestionItem>
        get() = subtopics.flatMap { it.questions }
}

/**
 * Exact TIMES MEDICO QUESTION BANK supplied for ENT – EAR, PSM, OPHTHALMOLOGY, and FMT.
 * Preserves exact wording, priority marks ([5], [3], [1], [-]), LAQ/SAQ/VSAQ grouping, and original order.
 */
object QuestionChecklistBank {

    private fun buildSubtopic(
        subjectId: String,
        subtopicId: String,
        code: String,
        title: String,
        note: String? = null,
        laq: List<Pair<ChecklistPriority, String>> = emptyList(),
        saq: List<Pair<ChecklistPriority, String>> = emptyList(),
        vsaq: List<Pair<ChecklistPriority, String>> = emptyList()
    ): ChecklistSubtopic {
        val items = mutableListOf<ChecklistQuestionItem>()
        var order = 1
        laq.forEachIndexed { idx, (prio, text) ->
            items.add(
                ChecklistQuestionItem(
                    id = "${subtopicId}_laq_${idx + 1}",
                    subjectId = subjectId,
                    subtopicId = subtopicId,
                    type = ChecklistQuestionType.LAQ,
                    priority = prio,
                    text = text,
                    orderIndex = order++
                )
            )
        }
        saq.forEachIndexed { idx, (prio, text) ->
            items.add(
                ChecklistQuestionItem(
                    id = "${subtopicId}_saq_${idx + 1}",
                    subjectId = subjectId,
                    subtopicId = subtopicId,
                    type = ChecklistQuestionType.SAQ,
                    priority = prio,
                    text = text,
                    orderIndex = order++
                )
            )
        }
        vsaq.forEachIndexed { idx, (prio, text) ->
            items.add(
                ChecklistQuestionItem(
                    id = "${subtopicId}_vsaq_${idx + 1}",
                    subjectId = subjectId,
                    subtopicId = subtopicId,
                    type = ChecklistQuestionType.VSAQ,
                    priority = prio,
                    text = text,
                    orderIndex = order++
                )
            )
        }
        return ChecklistSubtopic(
            id = subtopicId,
            subjectId = subjectId,
            code = code,
            title = title,
            note = note,
            questions = items
        )
    }

    private val P5 = ChecklistPriority.MOST_REPEATED
    private val P3 = ChecklistPriority.LESS_COMMON
    private val P1 = ChecklistPriority.HAS_SCOPE
    private val PM = ChecklistPriority.MINOR_TOPIC

    val subjects: List<ChecklistSubject> = listOf(
        // ============================================================
        // 1. ENT – EAR
        // ============================================================
        ChecklistSubject(
            id = "ent_ear",
            number = 1,
            shortTitle = "ENT – EAR",
            title = "1. ENT – EAR",
            subtopics = listOf(
                buildSubtopic(
                    subjectId = "ent_ear",
                    subtopicId = "ent_a",
                    code = "A",
                    title = "Anatomy, Physiology, Hearing Assessment, Hearing Loss and Vestibular System",
                    laq = listOf(
                        P5 to "Classify hearing loss; conductive hearing loss (causes, audiological tests, management).",
                        P5 to "Sensorineural hearing loss (causes, audiological tests, management)."
                    ),
                    saq = listOf(
                        P5 to "Anatomy of middle ear (probable LAQ); medial wall; muscles and their nerve supply.",
                        P5 to "Tympanic membrane: anatomy and labelled diagram.",
                        P5 to "Nerve supply of pinna; intratympanic muscles and functions.",
                        P5 to "Physiology of hearing; theories of hearing.",
                        P5 to "Middle ear transformer mechanism (impedance matching).",
                        P5 to "Organ of Corti; cristae and maculae.",
                        P5 to "Pure tone audiometry; tympanometry curves.",
                        P5 to "Tuning fork tests.",
                        P5 to "Impedance audiometry.",
                        P5 to "Noise-induced hearing loss.",
                        P5 to "Presbycusis.",
                        P5 to "Caloric test and significance.",
                        P5 to "Fistula test and significance.",
                        P5 to "BPPV: aetiology, features, treatment.",
                        P5 to "Epley's manoeuvre."
                    ),
                    vsaq = listOf(
                        P3 to "Anatomy of membranous labyrinth.",
                        P5 to "Macewen's triangle; aditus ad antrum.",
                        P5 to "Otoacoustic emissions.",
                        P5 to "Absolute bone conduction test, Rinne, Weber, Gelle, Bing (3M each).",
                        P5 to "Tympanoplasty.",
                        P5 to "Ototoxic drugs.",
                        P3 to "Malingering.",
                        P3 to "Dix-Hallpike manoeuvre; Hennebert's sign.",
                        P3 to "Electronystagmography."
                    )
                ),
                buildSubtopic(
                    subjectId = "ent_ear",
                    subtopicId = "ent_b",
                    code = "B",
                    title = "External Ear, Eustachian Tube, Middle Ear, COM and Complications",
                    laq = listOf(
                        P5 to "ASOM: aetiopathogenesis (routes, predisposing factors), features, management.",
                        P5 to "Secretory otitis media: aetiology, features, management.",
                        P5 to "CSOM, atticoantral type: pathogenesis, features, investigations, management.",
                        P5 to "CSOM, tubotympanic type: aetiology, features, investigations, management.",
                        P3 to "Acute coalescent mastoiditis."
                    ),
                    saq = listOf(
                        P5 to "Cholesteatoma: pathogenesis, features, management; theories.",
                        P5 to "Tubercular otitis media.",
                        P5 to "Otomycosis and management.",
                        P5 to "Malignant otitis externa.",
                        P5 to "Cerumen (wax) management.",
                        P5 to "Maggots in ear and management.",
                        P5 to "Types of TM perforation and clinical significance.",
                        P5 to "Lateral sinus thrombosis: features, treatment.",
                        P5 to "Acute mastoiditis; indications for cortical mastoidectomy.",
                        P3 to "Foreign body in ear and management.",
                        P3 to "Eustachian tube: anatomy and function.",
                        P3 to "Masked mastoiditis."
                    ),
                    vsaq = listOf(
                        P5 to "Hematoma auris.",
                        P5 to "Keratosis obturans.",
                        P5 to "Furunculosis of the ear.",
                        P5 to "Myringotomy.",
                        P5 to "Bezold's abscess.",
                        P5 to "Petrositis.",
                        P5 to "Gradenigo's syndrome.",
                        P3 to "Traumatic perforation of TM.",
                        P3 to "Glue ear.",
                        P3 to "Complications of otitis media (list).",
                        P1 to "Tympanosclerosis."
                    )
                ),
                buildSubtopic(
                    subjectId = "ent_ear",
                    subtopicId = "ent_c",
                    code = "C",
                    title = "Otosclerosis, Facial Nerve, Ménière's Disease, Tumours, Deaf Child and Surgery",
                    laq = listOf(
                        P5 to "Otosclerosis: aetiopathogenesis, features, types, differential diagnosis, investigations, treatment.",
                        P5 to "Ménière's disease: aetiopathogenesis, features, investigations, treatment.",
                        P5 to "Acoustic neuroma: site of origin, features, investigations, differential diagnosis, management; retrocochlear vs cochlear hearing loss."
                    ),
                    saq = listOf(
                        P5 to "Bell's palsy.",
                        P5 to "Electrodiagnostic tests for facial palsy.",
                        P5 to "Ramsay Hunt syndrome.",
                        P5 to "Frey's syndrome.",
                        P5 to "Acoustic neuroma (short note).",
                        P5 to "Glomus tumour.",
                        P5 to "NPPCD (National Programme for Prevention and Control of Deafness).",
                        P5 to "Cochlear implants.",
                        P5 to "BAHA.",
                        P5 to "Tinnitus: causes, investigations, management.",
                        P5 to "Otalgia: causes.",
                        P5 to "Cortical mastoidectomy.",
                        P5 to "Modified radical mastoidectomy.",
                        P5 to "Myringoplasty; grommet.",
                        P5 to "Vibrant Sound Bridge: mechanism, indications, pros and cons.",
                        P3 to "Course of facial nerve (intratemporal).",
                        P3 to "Topodiagnostic tests for facial nerve.",
                        P3 to "Treatment of acute Ménière's attack."
                    ),
                    vsaq = listOf(
                        P5 to "Carhart's notch.",
                        P5 to "Schwartze's sign.",
                        P3 to "Stapedial otosclerosis.",
                        P3 to "Vestibular schwannoma.",
                        P3 to "Hearing evaluation in deaf mutism.",
                        P3 to "Universal neonatal hearing screening.",
                        P3 to "Hearing aids.",
                        P1 to "Crocodile tears.",
                        P1 to "Lermoyez's syndrome."
                    )
                )
            )
        ),

        // ============================================================
        // 2. PSM
        // ============================================================
        ChecklistSubject(
            id = "psm",
            number = 2,
            shortTitle = "PSM",
            title = "2. PSM",
            subtopics = listOf(
                buildSubtopic(
                    subjectId = "psm",
                    subtopicId = "psm_a",
                    code = "A",
                    title = "Nutrition and Health",
                    laq = listOf(
                        P5 to "Malnutrition: define, classify PEM; causes and clinical features of severe form; indicators; prevention of PEM in India; family and community prevention.",
                        P5 to "Classify nutrients by chemical composition; balanced diet; role of fats.",
                        P5 to "Common nutritional problems in the community and health programmes for them.",
                        P5 to "Nutritional deficiency disorders in India; balanced diet; nutritional anaemia; Anaemia Mukt Bharat.",
                        P5 to "Components of nutritional assessment; community nutritional assessment; WHO dietary goals.",
                        P1 to "Methods of assessing nutritional status of a community; anthropometry in preschool children."
                    ),
                    saq = listOf(
                        P5 to "Pasteurisation of milk and milk-borne infections.",
                        P5 to "Fluorosis.",
                        P5 to "Xerophthalmia.",
                        P5 to "Iodine deficiency disorders; iodised salt.",
                        P5 to "Neurolathyrism and prevention (also asked under Environment).",
                        P5 to "Assessment of nutritional status.",
                        P5 to "Food fortification.",
                        P5 to "Food-borne diseases.",
                        P5 to "Role of dietary fibre.",
                        P5 to "Indian Reference Man and Woman.",
                        P3 to "Community nutrition programmes (describe any 2).",
                        P3 to "Food adulteration and prevention (food adulteration act).",
                        P3 to "Kwashiorkor vs marasmus.",
                        P1 to "Assessment of dietary intake; diet survey methods.",
                        P1 to "Fats and diseases; PUFA."
                    ),
                    vsaq = listOf(
                        P5 to "Midday meal programme.",
                        P5 to "Proximate principles.",
                        P3 to "Food standards.",
                        P3 to "Fat-soluble vitamins.",
                        P3 to "Epidemic dropsy.",
                        P3 to "Aflatoxins.",
                        P3 to "Reference protein.",
                        P1 to "Food additives."
                    )
                ),
                buildSubtopic(
                    subjectId = "psm",
                    subtopicId = "psm_b",
                    code = "B",
                    title = "Demography and Vital Statistics",
                    note = "Note: Measures of central tendency, dispersion, sampling and charts are biostatistics and not in this list. Do them only if time remains.",
                    laq = listOf(
                        P5 to "Population explosion; demographic trends in India; control measures.",
                        P5 to "Childhood mortality rates (IMR, PNMR, NNMR, U5MR, MMR); causes of neonatal, infant and perinatal mortality; preventive measures.",
                        P5 to "Maternal mortality rate: define, causes in India, prevention, national programmes."
                    ),
                    saq = listOf(
                        P5 to "Emergency contraception.",
                        P5 to "Demographic cycle (emphasis on India).",
                        P5 to "Fertility rates; TFR and NRR.",
                        P5 to "Classify contraceptives; hormonal contraceptives.",
                        P5 to "Barrier methods.",
                        P5 to "IUDs; ideal IUD candidate.",
                        P5 to "Merits and demerits of conventional contraceptives.",
                        P5 to "Sources and uses of health information.",
                        P5 to "Census in India.",
                        P5 to "Sample Registration System (SRS).",
                        P5 to "Civil Registration System (CRS).",
                        P5 to "Registration of vital events.",
                        P3 to "Age-sex pyramid.",
                        P3 to "Fertility-related statistics.",
                        P3 to "MTP and indications (MTP Act 2021).",
                        P3 to "Post-conceptional methods of family planning."
                    ),
                    vsaq = listOf(
                        P5 to "Application of demographic gap.",
                        P5 to "Define health information, biostatistics, vital statistics.",
                        P3 to "Eligible couples; couple protection rate.",
                        P3 to "Unmet need of family planning.",
                        P3 to "Sex ratio.",
                        P3 to "OCPs.",
                        P3 to "Post-operative advice after vasectomy.",
                        P3 to "Copper T, Pearl index, Mala-N and Mala-D.",
                        P3 to "Social marketing scheme.",
                        P1 to "National socio-demographic goals."
                    )
                ),
                buildSubtopic(
                    subjectId = "psm",
                    subtopicId = "psm_c",
                    code = "C",
                    title = "Environment and Health",
                    laq = listOf(
                        P5 to "Safe, wholesome, potable water; drinking water standards; large-scale purification; household purification; microbiological indicators; surveillance of water quality.",
                        P3 to "Modern sewage treatment plant.",
                        P5 to "Air pollution: define, causes and sources, effects, monitoring/prevention/control, indoor air pollution, indicators."
                    ),
                    saq = listOf(
                        P5 to "Rapid sand filter and slow sand filter; differences.",
                        P5 to "Oxidation pond.",
                        P5 to "Super chlorination, residual chlorine, break-point chlorination.",
                        P5 to "Rural housing standards.",
                        P5 to "Global warming: causes and effects.",
                        P5 to "Methods of solid waste disposal.",
                        P5 to "Integrated Vector Control Management (IVCM).",
                        P5 to "Ionising radiation: sources, biological effects, prevention.",
                        P5 to "Noise pollution: effects, sources, prevention, control.",
                        P5 to "Classification of latrines; sanitary toilet (RCA); water seal latrine.",
                        P5 to "Septic tank.",
                        P5 to "Composting.",
                        P3 to "Disposal of sewage.",
                        P3 to "Indoor air pollution and prevention.",
                        P3 to "Biological effects of radiation.",
                        P3 to "Swimming pool sanitation."
                    ),
                    vsaq = listOf(
                        P5 to "Thermal comfort.",
                        P5 to "Horrocks test.",
                        P5 to "Sanitation barrier.",
                        P5 to "Sanitary awakening.",
                        P3 to "Criteria for overcrowding.",
                        P3 to "Disinfection of wells during epidemics."
                    )
                ),
                buildSubtopic(
                    subjectId = "psm",
                    subtopicId = "psm_d",
                    code = "D",
                    title = "Epidemiology Basics and Screening",
                    laq = listOf(
                        P3 to "Epidemic, endemic, pandemic, sporadic; steps in investigation of an epidemic.",
                        P5 to "Types of RCT; steps in conducting an RCT.",
                        P5 to "Define epidemiology; classify epidemiological studies; case-control study (steps, pros, cons, examples); cohort study (steps, pros, cons, examples).",
                        P3 to "Modes of transmission with examples; preventive measures.",
                        P3 to "Screening: define; criteria for disease and test; evaluation measures.",
                        P5 to "Screening for diseases; suitable disease characteristics; test attributes for diabetes in an urban underprivileged area."
                    ),
                    saq = listOf(
                        P5 to "Case-control vs cohort study.",
                        P5 to "Quarantine vs isolation.",
                        P5 to "Bias in epidemiological studies.",
                        P5 to "Tools of measurement: rate, ratio, proportion.",
                        P5 to "Incidence vs prevalence.",
                        P5 to "Open vial policy; National Immunisation Schedule.",
                        P5 to "AEFI.",
                        P5 to "Emporiatrics and travellers health.",
                        P5 to "Types of screening tests; screening vs diagnostic test.",
                        P5 to "Sensitivity and specificity.",
                        P3 to "Confounding factors and their effect on results.",
                        P3 to "Cold chain system.",
                        P3 to "Nosocomial infections and control.",
                        P3 to "Carrier: types.",
                        P3 to "Live attenuated vs killed vaccines.",
                        P3 to "Types of epidemics; epidemic curves; short-term fluctuations."
                    ),
                    vsaq = listOf(
                        P5 to "Randomisation.",
                        P5 to "Berksonian bias with example.",
                        P5 to "Secondary attack rate.",
                        P5 to "Spot map.",
                        P5 to "Herd immunity; Vaccine Vial Monitor.",
                        P5 to "3 methods of random sampling.",
                        P5 to "Transovarian and transstadial transmission with examples.",
                        P5 to "Lead time.",
                        P3 to "Uses of epidemiology.",
                        P3 to "Migration studies.",
                        P3 to "Importance of incubation period.",
                        P3 to "Validity of screening test.",
                        P3 to "Uses of screening test.",
                        P1 to "Correlation and regression coefficient."
                    )
                )
            )
        ),

        // ============================================================
        // 3. OPHTHALMOLOGY
        // ============================================================
        ChecklistSubject(
            id = "ophthalmology",
            number = 3,
            shortTitle = "Ophthalmology",
            title = "3. OPHTHALMOLOGY",
            subtopics = listOf(
                buildSubtopic(
                    subjectId = "ophthalmology",
                    subtopicId = "ophth_a",
                    code = "A",
                    title = "Anatomy, Physiology, Optics, Refraction and Accommodation",
                    note = "Note: Asthenopia has no questions in this bank. Read it from your textbook.",
                    laq = listOf(
                        P5 to "Emmetropia and myopia: aetiology, types, clinical features, management.",
                        P5 to "Ametropia and hypermetropia: aetiology, types, features, complications, management."
                    ),
                    saq = listOf(
                        P5 to "Visual pathway and field defects; macular sparing; pathway with diagram.",
                        P5 to "Colour vision and colour blindness.",
                        P5 to "Trichromatic theory; any 4 colour vision tests.",
                        P5 to "Pupillary pathway with diagram; abnormalities; 2 causes of RAPD.",
                        P5 to "Aphakia: signs, symptoms, management.",
                        P5 to "Astigmatism: types, aetiology, management.",
                        P5 to "Presbyopia.",
                        P5 to "Pathological myopia.",
                        P5 to "3 uses of prisms; contact lens (uses, pros, cons); uses of convex lens.",
                        P3 to "Ciliary ganglion.",
                        P3 to "Extraocular muscles; cardinal positions of gaze."
                    ),
                    vsaq = listOf(
                        P5 to "Visual acuity.",
                        P5 to "Marcus Gunn pupil, Argyll Robertson pupil, Adie's pupil.",
                        P3 to "Rods and cones.",
                        P3 to "Layers of cornea.",
                        P3 to "Structure and layers of retina.",
                        P3 to "Crystalline lens parts with diagram.",
                        P3 to "Pseudophakia.",
                        P1 to "Optical diagrams of emmetropia, myopia, hypermetropia.",
                        P1 to "LASIK; radial keratotomy."
                    )
                ),
                buildSubtopic(
                    subjectId = "ophthalmology",
                    subtopicId = "ophth_b",
                    code = "B",
                    title = "Conjunctiva, Eyelids and Orbit",
                    laq = listOf(
                        P5 to "Ophthalmia neonatorum: aetiology, features, complications, management.",
                        P5 to "Trachoma: define, WHO classification, features, complications, management (SAFE).",
                        P5 to "Case: 40-year-old woman, bilateral asymmetrical axial proptosis. Differential diagnosis; signs to look for; causes; surgical correction."
                    ),
                    saq = listOf(
                        P5 to "Vernal keratoconjunctivitis.",
                        P5 to "Pterygium (treatment of recurrent pterygium).",
                        P5 to "Phlyctenular conjunctivitis.",
                        P5 to "Ptosis; classification; surgery for congenital ptosis.",
                        P5 to "Ectropion.",
                        P5 to "Entropion.",
                        P5 to "Blepharitis.",
                        P5 to "Chalazion.",
                        P5 to "Trichiasis.",
                        P5 to "Structure of upper eyelid with labelled diagram.",
                        P5 to "Proptosis.",
                        P5 to "Orbital cellulitis; preseptal vs orbital cellulitis.",
                        P5 to "Cavernous sinus thrombosis.",
                        P5 to "Eye signs in thyroid disorders.",
                        P5 to "Blow-out fracture.",
                        P5 to "Causes of enophthalmos and exophthalmos.",
                        P3 to "Allergic conjunctivitis: aetiology, features, management."
                    ),
                    vsaq = listOf(
                        P5 to "Subconjunctival haemorrhage.",
                        P5 to "Lagophthalmos.",
                        P5 to "Hordeolum internum and externum.",
                        P5 to "Symblepharon.",
                        P5 to "Horner syndrome.",
                        P3 to "Angular conjunctivitis.",
                        P3 to "Pannus: causes, management.",
                        P3 to "Indications of tarsorrhaphy.",
                        P1 to "Pseudomembranous vs membranous conjunctivitis.",
                        P1 to "Pseudopterygium."
                    )
                )
            )
        ),

        // ============================================================
        // 4. FMT
        // ============================================================
        ChecklistSubject(
            id = "fmt",
            number = 4,
            shortTitle = "FMT",
            title = "4. FMT",
            subtopics = listOf(
                buildSubtopic(
                    subjectId = "fmt",
                    subtopicId = "fmt_a",
                    code = "A",
                    title = "Introduction, Legal Procedures and Medical Jurisprudence",
                    laq = listOf(
                        P5 to "Inquest: define; police inquest (174 CrPC); magistrate inquest (176 CrPC); other types."
                    ),
                    saq = listOf(
                        P5 to "Dying declaration and dying deposition.",
                        P5 to "Summons and related laws; conduct money.",
                        P5 to "Procedure of recording evidence in court.",
                        P5 to "Witness; hostile witness.",
                        P5 to "Professional misconduct.",
                        P5 to "Euthanasia.",
                        P5 to "Privileged communication (at least 3 examples).",
                        P5 to "Medical negligence: types, examples.",
                        P3 to "Evidence (Sec 3 IEA); types of medical evidence.",
                        P3 to "Functions of National Medical Commission.",
                        P3 to "Consent; informed consent.",
                        P1 to "Classify criminal offences; cognizable vs non-cognizable; bailable and non-bailable."
                    ),
                    vsaq = listOf(
                        P5 to "Dichotomy; penal erasure; res ipsa loquitur; therapeutic misadventure; doctrine of respondeat superior.",
                        P3 to "Definition of forensic medicine; perjury; leading questions (141, 142, 143 IEA).",
                        P1 to "Laws related to criminal negligence."
                    )
                ),
                buildSubtopic(
                    subjectId = "fmt",
                    subtopicId = "fmt_b",
                    code = "B",
                    title = "Identification, Death and Causes of Death",
                    saq = listOf(
                        P5 to "Medicolegal importance of age.",
                        P5 to "Hermaphroditism.",
                        P5 to "Gustafson's method (APSRTC).",
                        P5 to "Cephalic index and types with examples.",
                        P5 to "Define death (Sec 46 IPC); types of death.",
                        P5 to "Brain death (cortical, brainstem, whole brain).",
                        P3 to "Age of eruption of permanent teeth; mixed dentition.",
                        P3 to "Tattoo marks and MLI.",
                        P3 to "Dactylography and MLI.",
                        P3 to "DNA profiling and applications."
                    ),
                    vsaq = listOf(
                        P5 to "Suspended animation; atria mortis (tripod of life); causes of sudden death; syncope; tache noire sclerotique.",
                        P3 to "Corpus delicti.",
                        P3 to "Barr body and MLI.",
                        P3 to "Poroscopy.",
                        P1 to "Computer-aided video skull superimposition.",
                        P1 to "MCCD.",
                        PM to "THOTA 1994 (not in the bank; read from your textbook)."
                    )
                ),
                buildSubtopic(
                    subjectId = "fmt",
                    subtopicId = "fmt_c",
                    code = "C",
                    title = "Postmortem Changes and Medico-Legal Autopsy",
                    laq = listOf(
                        P5 to "Changes after death: immediate, early, late."
                    ),
                    saq = listOf(
                        P5 to "Algor mortis and MLI.",
                        P5 to "Livor mortis and MLI.",
                        P5 to "Rigor mortis; Nysten's rule; MLI.",
                        P5 to "Mummification and MLI.",
                        P5 to "Adipocere and MLI.",
                        P5 to "Cadaveric spasm vs rigor mortis.",
                        P5 to "Types of incisions; autopsy techniques.",
                        P5 to "Exhumation and procedure.",
                        P3 to "Putrefaction and MLI."
                    ),
                    vsaq = listOf(
                        P3 to "Postmortem caloricity.",
                        P3 to "Cadaveric spasm and MLI.",
                        P3 to "Marbling of skin.",
                        P3 to "Psychological, negative, obscure and virtual autopsy.",
                        P3 to "Objectives of medicolegal postmortem.",
                        P3 to "Postmortem artefacts.",
                        P3 to "Viscera preservation.",
                        P1 to "Forensic vs clinical autopsy."
                    )
                ),
                buildSubtopic(
                    subjectId = "fmt",
                    subtopicId = "fmt_d",
                    code = "D",
                    title = "Mechanical Injuries and Firearm Injuries",
                    laq = listOf(
                        P5 to "Injury (IPC 44); classify mechanical injuries; abrasions (mechanism, types, MLI).",
                        P5 to "Stab injury; contusion (types, MLI, ageing of bruise); lacerations (types, MLI).",
                        P3 to "Chop wound features; chop vs lacerated wound; suicidal vs homicidal cut throat.",
                        P3 to "Classify firearms; wound of entry by shotgun at different ranges; entry vs exit wounds."
                    ),
                    saq = listOf(
                        P5 to "Antemortem vs postmortem wound.",
                        P5 to "Grievous hurt (IPC 320)."
                    ),
                    vsaq = listOf(
                        P5 to "Defence wounds.",
                        P5 to "Choking of a firearm.",
                        P5 to "Abrasion collar.",
                        P3 to "Split laceration (incised-looking lacerated wound).",
                        P3 to "Fabricated wounds.",
                        P3 to "Incised wounds.",
                        P3 to "Hara-kiri.",
                        P3 to "Brush burn.",
                        P3 to "Hesitation cuts.",
                        P3 to "Patterned bruise.",
                        P3 to "Dowry death.",
                        P3 to "Ricochet bullet; tandem (piggyback) bullet; dum-dum bullet.",
                        P1 to "Bore of a firearm."
                    )
                ),
                buildSubtopic(
                    subjectId = "fmt",
                    subtopicId = "fmt_e",
                    code = "E",
                    title = "Sexual Jurisprudence",
                    laq = listOf(
                        P5 to "Abortion: define, classify; criminal abortion; diagnosis and evidence in dead; methods; MLI and legal sections; complications.",
                        P5 to "Rape (Sec 375): define; classify sexual offences; examination of a rape victim.",
                        P5 to "Case: 12-year-old boy, alleged sodomy. Legal points on homosexuality; sections charged (IPC 377); habitual vs non-habitual findings; materials to collect."
                    ),
                    saq = listOf(
                        P5 to "Signs of pregnancy (positive, probable, presumptive).",
                        P5 to "Defloration vs virginity.",
                        P5 to "Signs of recent delivery in living and dead.",
                        P5 to "Hymen: types, MLI.",
                        P5 to "Signs of virginity.",
                        P5 to "True virgin vs false virgin.",
                        P5 to "MTP Act 2021: salient features, rules, MLI.",
                        P5 to "Infanticide: MLI; acts of commission and omission.",
                        P5 to "Hydrostatic test.",
                        P5 to "Viability, live birth, still birth.",
                        P5 to "Signs of live birth and dead-born foetus.",
                        P3 to "Impotence, sterility, frigidity: causes, MLI.",
                        P3 to "Artificial insemination: indications, MLI.",
                        P3 to "MLI of pregnancy.",
                        P3 to "POCSO Act 2012.",
                        P3 to "Sexual perversions: tribadism, buggery, frotteurism, bestiality, sadism, masochism, necrophilia and necrophagia, exhibitionism, transvestism, voyeurism, catamite and pederasty."
                    ),
                    vsaq = listOf(
                        P5 to "Abortion stick.",
                        P5 to "Statutory rape.",
                        P5 to "Indecent assault.",
                        P3 to "Surrogate mother.",
                        P3 to "Superfoetation and superfecundation.",
                        P3 to "Lochia and its types.",
                        P3 to "Atavism, suppositious child, posthumous child: MLI.",
                        P3 to "Quod de hanc.",
                        P3 to "Precipitate labour.",
                        P3 to "SIDS (cot death).",
                        P3 to "Battered baby syndrome.",
                        P3 to "Incest.",
                        P3 to "Maceration.",
                        P3 to "Spalding's sign.",
                        P1 to "Phantom pregnancy.",
                        P1 to "Shaken baby syndrome; Munchausen syndrome."
                    )
                )
            )
        )
    )

    val allQuestions: List<ChecklistQuestionItem> = subjects.flatMap { it.allQuestions }

    val totalQuestionCount: Int = allQuestions.size
}
