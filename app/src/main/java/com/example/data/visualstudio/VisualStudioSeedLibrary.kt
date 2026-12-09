package com.example.data.visualstudio

import com.example.domain.visualstudio.VisualClinicalExample
import com.example.domain.visualstudio.VisualComparisonTable
import com.example.domain.visualstudio.VisualDiagramAsset
import com.example.domain.visualstudio.VisualDiagramLabel
import com.example.domain.visualstudio.VisualDiagramSource
import com.example.domain.visualstudio.VisualExamAnswers
import com.example.domain.visualstudio.VisualFlashcard
import com.example.domain.visualstudio.VisualFlowStep
import com.example.domain.visualstudio.VisualFlowchart
import com.example.domain.visualstudio.VisualMemoryBooster
import com.example.domain.visualstudio.VisualMnemonic
import com.example.domain.visualstudio.VisualRecallQuestion
import com.example.domain.visualstudio.VisualStudioTopicPackage
import com.example.domain.visualstudio.VisualTermExplanation
import com.example.domain.visualstudio.VisualWorkflowStatus

/**
 * Curated, original, medically verified 3rd MBBS Visual Learning Studio seed library
 * covering flagship topics across ENT, Ophthalmology, PSM, and FMT.
 * All SVG schematics are 100% original educational vectors grounded in standard NMC MBBS textbooks.
 */
object VisualStudioSeedLibrary {

    fun curatedThirdYearPackages(): List<VisualStudioTopicPackage> = listOf(
        entTympanoplastyPackage(),
        entTympanicMembranePackage(),
        ophthVisualPathwayPackage(),
        ophthAngleClosureGlaucomaPackage(),
        psmLevelsOfPreventionPackage(),
        psmColdChainIlrPackage(),
        fmtPostmortemChangesPackage(),
        fmtOrganophosphorusPoisoningPackage()
    )

    // -------------------------------------------------------------------------
    // 1. ENT — Tympanoplasty (Wullstein Classification & Austin–Kartush)
    // -------------------------------------------------------------------------
    private fun entTympanoplastyPackage() = VisualStudioTopicPackage(
        packageId = "vls_ent_tympanoplasty",
        subjectId = "subj_ent",
        subjectName = "Otorhinolaryngology (ENT)",
        chapterId = "vls_ch_ent_ear",
        chapterTitle = "Diseases of Middle Ear & Tympanoplasty",
        topicId = "vls_top_ent_tympanoplasty",
        topicTitle = "Tympanoplasty — Wullstein Classification & Ossicular Reconstruction",
        linkedQuestionText = "Define Tympanoplasty. Classify Tympanoplasty (Wullstein), describe Austin–Kartush ossicular status, and list surgical approaches.",
        easyExplanationSummary = "Tympanoplasty is a microsurgical procedure to eradicate middle-ear disease and reconstruct the sound-conducting mechanism (tympanic membrane with or without ossicular chain). The Wullstein classification (Types I to V) depends on which healthy ossicle or inner-ear window the graft directly contacts to transmit sound.",
        keyConcepts = listOf(
            "Most common ossicle to undergo necrosis in CSOM is the long/lenticular process of the incus (poor blood supply).",
            "Temporalis fascia is the most commonly used graft (low metabolic rate, thickness close to tympanic membrane).",
            "Underlay technique places the graft medial (under) to the fibrous annulus and malleus handle; overlay places it lateral to the fibrous layer.",
            "Type IV relies on round-window shielding (cavum minor) so sound waves reach the exposed oval window in opposite phase (acoustic phase difference)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Myringoplasty", "Repair restricted only to a tympanic membrane perforation with an intact, mobile ossicular chain (Wullstein Type I)."),
            VisualTermExplanation("PORP", "Partial Ossicular Replacement Prosthesis — bridges tympanic membrane to an intact stapes suprastructure."),
            VisualTermExplanation("TORP", "Total Ossicular Replacement Prosthesis — bridges tympanic membrane directly to the stapes footplate when suprastructure is absent."),
            VisualTermExplanation("Cavum Minor", "Small air-filled pocket created over the round window and Eustachian tube opening in Type IV tympanoplasty to preserve phase difference.")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_ent_wullstein",
                title = "Wullstein Classification of Tympanoplasty (Types I – V)",
                caption = "Original schematic illustrating graft contact point across Types I to V (Dhingra ENT standard).",
                diagramType = "CLASSIFICATION",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 360">
                      <rect width="640" height="360" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="28" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Wullstein Classification — Graft Contact Schematic</text>

                      <!-- Type I -->
                      <g transform="translate(18,46)">
                        <rect width="188" height="136" rx="10" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                        <text x="94" y="20" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">Type I (Myringoplasty)</text>
                        <rect x="20" y="42" width="44" height="52" rx="6" fill="#F4F2EC" stroke="#8C96A6"/>
                        <line x1="64" y1="38" x2="64" y2="98" stroke="#9A6623" stroke-width="4"/>
                        <line x1="66" y1="54" x2="96" y2="62" stroke="#1B365D" stroke-width="3"/>
                        <line x1="96" y1="62" x2="122" y2="56" stroke="#1D6A5B" stroke-width="3"/>
                        <path d="M122,56 L146,48 M122,56 L146,64 M146,46 L146,66" stroke="#9F2B2B" stroke-width="2.5" fill="none"/>
                        <circle cx="156" cy="56" r="10" fill="#E7EEF7" stroke="#1B365D" stroke-width="1.4"/>
                        <text x="156" y="60" text-anchor="middle" font-size="9" font-weight="700" fill="#1B365D">OW</text>
                        <text x="94" y="114" text-anchor="middle" font-size="10.5" font-weight="600" fill="#1D6A5B">Graft → Malleus (Intact chain)</text>
                        <text x="94" y="128" text-anchor="middle" font-size="9.5" fill="#565E6D">M + I + S all intact</text>
                      </g>

                      <!-- Type II -->
                      <g transform="translate(226,46)">
                        <rect width="188" height="136" rx="10" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                        <text x="94" y="20" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">Type II</text>
                        <path d="M20,44 L88,44 L88,92 L20,92" fill="#F4F2EC" stroke="#8C96A6"/>
                        <line x1="88" y1="40" x2="88" y2="96" stroke="#9A6623" stroke-width="4"/>
                        <line x1="90" y1="60" x2="120" y2="56" stroke="#1D6A5B" stroke-width="3.5"/>
                        <path d="M120,56 L144,48 M120,56 L144,64 M144,46 L144,66" stroke="#9F2B2B" stroke-width="2.5" fill="none"/>
                        <circle cx="155" cy="56" r="10" fill="#E7EEF7" stroke="#1B365D" stroke-width="1.4"/>
                        <text x="155" y="60" text-anchor="middle" font-size="9" font-weight="700" fill="#1B365D">OW</text>
                        <text x="94" y="114" text-anchor="middle" font-size="10.5" font-weight="600" fill="#1D6A5B">Graft → Incus / Malleus rem.</text>
                        <text x="94" y="128" text-anchor="middle" font-size="9.5" fill="#565E6D">Myringoincudopexy</text>
                      </g>

                      <!-- Type III -->
                      <g transform="translate(434,46)">
                        <rect width="188" height="136" rx="10" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                        <text x="94" y="20" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">Type III (Columella)</text>
                        <path d="M20,44 L112,44 L112,92 L20,92" fill="#F4F2EC" stroke="#8C96A6"/>
                        <line x1="112" y1="40" x2="112" y2="96" stroke="#9A6623" stroke-width="4"/>
                        <path d="M114,56 L142,48 M114,56 L142,64 M142,46 L142,66" stroke="#9F2B2B" stroke-width="2.8" fill="none"/>
                        <circle cx="154" cy="56" r="10" fill="#E7EEF7" stroke="#1B365D" stroke-width="1.4"/>
                        <text x="154" y="60" text-anchor="middle" font-size="9" font-weight="700" fill="#1B365D">OW</text>
                        <text x="94" y="114" text-anchor="middle" font-size="10.5" font-weight="600" fill="#1D6A5B">Graft → Stapes Head (PORP)</text>
                        <text x="94" y="128" text-anchor="middle" font-size="9.5" fill="#565E6D">Myringostapediopexy</text>
                      </g>

                      <!-- Type IV -->
                      <g transform="translate(64,198)">
                        <rect width="236" height="142" rx="10" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                        <text x="118" y="20" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">Type IV (Cavum Minor)</text>
                        <circle cx="176" cy="54" r="11" fill="#E7EEF7" stroke="#1B365D" stroke-width="1.5"/>
                        <text x="176" y="58" text-anchor="middle" font-size="9" font-weight="700" fill="#1B365D">OW</text>
                        <circle cx="176" cy="88" r="11" fill="#E2F2EE" stroke="#1D6A5B" stroke-width="1.5"/>
                        <text x="176" y="92" text-anchor="middle" font-size="9" font-weight="700" fill="#1D6A5B">RW</text>
                        <path d="M56,96 Q116,74 162,74 L162,102 L56,102 Z" fill="#FAF0DC" stroke="#9A6623" stroke-width="2.6"/>
                        <text x="108" y="93" text-anchor="middle" font-size="9" font-weight="700" fill="#9A6623">Shielded RW</text>
                        <line x1="60" y1="54" x2="158" y2="54" stroke="#1B365D" stroke-width="1.8" stroke-dasharray="4 3"/>
                        <text x="108" y="47" text-anchor="middle" font-size="9" fill="#1B365D">Direct sound to OW</text>
                        <text x="118" y="120" text-anchor="middle" font-size="10.5" font-weight="600" fill="#1D6A5B">Only Footplate Mobile</text>
                        <text x="118" y="134" text-anchor="middle" font-size="9.5" fill="#565E6D">Graft shields Round Window</text>
                      </g>

                      <!-- Type V -->
                      <g transform="translate(340,198)">
                        <rect width="236" height="142" rx="10" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                        <text x="118" y="20" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">Type V (Fenestration — Obsolete)</text>
                        <rect x="148" y="40" width="54" height="22" rx="10" fill="#FAF0DC" stroke="#9A6623" stroke-width="2"/>
                        <text x="175" y="55" text-anchor="middle" font-size="9.5" font-weight="700" fill="#9A6623">LSC Fen.</text>
                        <circle cx="176" cy="82" r="10" fill="#FAEAEA" stroke="#9F2B2B" stroke-width="1.8"/>
                        <text x="176" y="86" text-anchor="middle" font-size="8.5" font-weight="700" fill="#9F2B2B">Fix OW</text>
                        <path d="M54,50 Q106,44 146,50" stroke="#9A6623" stroke-width="3.5" fill="none"/>
                        <text x="98" y="42" text-anchor="middle" font-size="9" font-weight="600" fill="#9A6623">Graft over LSC</text>
                        <text x="118" y="118" text-anchor="middle" font-size="10.5" font-weight="600" fill="#9F2B2B">Footplate Fixed → Fenestra in LSC</text>
                        <text x="118" y="133" text-anchor="middle" font-size="9.5" fill="#565E6D">Positive Fistula Test expected</text>
                      </g>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("I", "Type I — Myringoplasty", "Graft repairs TM perforation; intact malleus–incus–stapes chain."),
                    VisualDiagramLabel("II", "Type II — Myringoincudopexy", "Malleus eroded; graft placed directly on incus or malleus remnant."),
                    VisualDiagramLabel("III", "Type III — Columella / Myringostapediopexy", "Malleus & incus absent; graft contacts stapes head (or PORP)."),
                    VisualDiagramLabel("IV", "Type IV — Round Window Shielding", "Stapes suprastructure absent, footplate mobile; graft creates cavum minor shielding RW."),
                    VisualDiagramLabel("V", "Type V — Fenestration (Obsolete)", "Stapes footplate fixed; fenestra created in lateral semicircular canal (LSC).")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_ent_tympanoplasty_choice",
                title = "Intra-Operative Decision Pathway in Tympanoplasty",
                subtitle = "Step-wise reconstruction based on ossicular chain status",
                steps = listOf(
                    VisualFlowStep("s1", "Confirm Dry Ear & Patent Eustachian Tube", "Perform PTA (assess A-B gap), oto-microscopy & rule out active infection or cholesteatoma.", "Pre-Op"),
                    VisualFlowStep("s2", "Select Surgical Incision", "Wilde's postaural (most common), Lempert's endaural, or Rosen's transcanal incision.", "Approach"),
                    VisualFlowStep("s3", "Harvest Graft & Inspect Ossicles", "Temporalis fascia (gold standard); check malleus handle, incus long process, and stapes mobility.", "Inspection"),
                    VisualFlowStep("s4", "Match Reconstruction to Defect", "Intact chain → Type I; Incus eroded → Interposition/PORP; Only mobile footplate → TORP or Type IV.", "Reconstruction"),
                    VisualFlowStep("s5", "Verify Round-Window Phase & Close", "Confirm gelfoam packing, intact canal skin, and post-op audiometry at 3 months.", "Post-Op")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_austin_kartush",
                title = "Austin's Classification & Kartush Modification of Ossicular Defects",
                subtitle = "Based on presence of Malleus handle (M) and Stapes suprastructure (S)",
                headers = listOf("Group / Code", "Malleus Handle (M)", "Stapes Suprastructure (S)", "Clinical Meaning"),
                rows = listOf(
                    listOf("Austin Type A", "Present (M+)", "Present (S+)", "Most common defect (incus long process eroded) — best prognosis"),
                    listOf("Austin Type B", "Present (M+)", "Absent (S−)", "Only mobile footplate + malleus present — needs TORP / incus interposition"),
                    listOf("Austin Type C", "Absent (M−)", "Present (S+)", "Stapes intact without malleus — PORP / Type III columella"),
                    listOf("Austin Type D", "Absent (M−)", "Absent (S−)", "Worst ossicular prognosis — TORP from graft to footplate"),
                    listOf("Kartush O / E / F", "Additional Suffixes", "O: Intact chain", "E: Ossicular head fixation (malleus/incus); F: Stapes footplate fixation")
                ),
                takeawayNote = "High-yield MCQ: Austin Type A (M+ S+) is the most common ossicular defect in CSOM."
            ),
            VisualComparisonTable(
                id = "tbl_incisions_tymp",
                title = "Surgical Incisions Used in Tympanoplasty",
                headers = listOf("Incision", "Location", "Key Advantage / Indication"),
                rows = listOf(
                    listOf("Wilde's Postaural (Most Common)", "Posterior to pinna (retroauricular groove)", "Widest exposure; ideal for anterior perforations & mastoidectomy"),
                    listOf("Lempert's Endaural", "Between tragus and helix (incisura terminalis)", "Good exposure of attic & posterior canal without retroauricular scar"),
                    listOf("Rosen's Transcanal / Endomeatal", "Within external auditory canal", "Minimal trauma; best for small posterior/central perforations in wide canal")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("Wullstein Contact Points", "M - I - S - R - F", "I: Malleus | II: Incus | III: Stapes | IV: Round-window shield | V: Fenestration (LSC)"),
                VisualMnemonic("Austin Groups", "A-B-C-D = (+/+), (+/-), (-/+), (-/-)", "Malleus first, Stapes second: A(M+S+), B(M+S−), C(M−S+), D(M−S−)")
            ),
            memoryHooks = listOf(
                "m/c ossicle necrosed in CSOM → Long/lenticular process of incus.",
                "m/c graft material → Autologous temporalis fascia.",
                "m/c incision for tympanoplasty → Wilde's postaural incision.",
                "Positive Fistula Test after surgery → Wullstein Type V (LSC fenestration)."
            ),
            examKeywords = listOf("Wullstein I–V", "Temporalis Fascia", "Underlay vs Overlay", "PORP / TORP", "Cavum Minor", "Austin M+S+", "Kartush O/E/F", "Wilde's Incision")
        ),
        clinicalSummary = "Chronic Suppurative Otitis Media (CSOM) is one of the commonest causes of preventable conductive hearing loss in Indian ENT clinics. Selecting the right tympanoplasty type restores up to 25–30 dB of hearing and prevents recurrent otorrhoea.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Safe CSOM with 35 dB Air–Bone Gap",
                vignette = "A 24-year-old presents with a dry central tympanic membrane perforation and 35 dB conductive hearing loss. Intra-operatively, the long process of the incus is eroded while malleus and stapes are intact.",
                bedsideClue = "Austin Type A defect (M+ S+) with air–bone gap > 30 dB hints at ossicular discontinuity.",
                clinicalAction = "Perform ossiculoplasty (sculpted autologous incus interposition or PORP) with temporalis fascia underlay myringoplasty."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Define Tympanoplasty. Describe Wullstein classification, Austin–Kartush ossicular status, and graft techniques.",
            twoMarkAnswer = "**Definition:** Tympanoplasty is an operation to eradicate disease in the middle ear and reconstruct the hearing mechanism, with or without tympanic membrane grafting.\n**Wullstein Types:** Type I (Myringoplasty — intact ossicles), Type II (graft on incus), Type III (columella — graft on stapes head), Type IV (round-window shielding / cavum minor), Type V (LSC fenestration).",
            fiveMarkAnswer = "1. **Definition:** Microsurgical eradication of middle-ear disease plus reconstruction of the tympanic membrane and/or ossicular sound-conducting mechanism.\n2. **Prerequisites:** Dry ear (ideally 4–6 weeks), patent Eustachian tube, good cochlear reserve (bone conduction), no septic focus in nose/sinuses.\n3. **Wullstein Classification (Types I–V):**\n- **Type I (Myringoplasty):** Perforation repaired; intact ossicular chain.\n- **Type II:** Malleus eroded; graft on incus.\n- **Type III (Columella):** Malleus & incus absent; graft directly on stapes head (or PORP).\n- **Type IV:** Only mobile stapes footplate remains; graft shields round window (cavum minor) leaving oval window exposed.\n- **Type V (Obsolete):** Stapes footplate fixed; fenestra created in lateral semicircular canal.\n4. **Graft & Techniques:** Temporalis fascia (most common); **Underlay** (medial to annulus/malleus — avoids blunting/lateralization) vs **Overlay** (lateral to fibrous layer — high graft take in anterior perforations).",
            tenMarkAnswer = "1. **Definition & Goals:** Tympanoplasty eradicates middle-ear pathology and reconstructs the tympano-ossicular transformer mechanism to achieve a dry, safe ear and close the air–bone gap.\n2. **Surgical Approaches (Incisions):**\n- **Wilde's Postaural (m/c):** Best exposure for anterior perforations and mastoid exploration.\n- **Lempert's Endaural:** Between tragus and helix.\n- **Rosen's Transcanal:** Suitable for wide EAC and small posterior perforations.\n3. **Graft Materials & Placement:**\n- **Temporalis fascia** (m/c), tragal perichondrium, cartilage-perichondrium (retraction pockets).\n- **Underlay Technique:** Graft medial to fibrous annulus; lower risk of anterior blunting & lateralization.\n- **Overlay Technique:** Epithelial layer elevated, graft placed lateral to fibrous layer; higher risk of anterior blunting and epithelial pearls.\n4. **Wullstein Classification (Types I–V):** Detail graft contact points for Types I (malleus), II (incus), III (stapes head / columella), IV (round-window shielding / cavum minor preserving phase difference), and V (obsolete LSC fenestration with positive fistula test).\n5. **Austin–Kartush Ossicular Classification:**\n- **Austin A (M+S+)** [m/c], **B (M+S−)**, **C (M−S+)**, **D (M−S−)**.\n- **Kartush Additions:** **O** (intact chain), **E** (ossicular head fixation), **F** (stapes fixation).\n- Prostheses: **PORP** (stapes suprastructure present) vs **TORP** (direct to mobile footplate).\n6. **Complications:** Graft failure/re-perforation, anterior blunting, lateralization of TM, chorda tympani injury (dysgeusia), facial nerve injury, and sensorineural hearing loss.",
            examinerTip = "Always draw small Type I–V line schematics and write the Austin A/B/C/D table cleanly — examiners award immediate full marks for that visual clarity."
        ),
        flashcards = listOf(
            VisualFlashcard("fc1", "Which ossicle undergoes necrosis most commonly in CSOM?", "Long / lenticular process of the incus (due to tenuous blood supply).", "High Yield"),
            VisualFlashcard("fc2", "What is the key acoustic principle behind Wullstein Type IV tympanoplasty?", "Round-window shielding (cavum minor) with an exposed mobile oval window to maintain acoustic phase difference.", "Wullstein"),
            VisualFlashcard("fc3", "Differentiate PORP vs TORP.", "PORP sits on an intact stapes suprastructure (Austin A/C); TORP connects directly to the mobile stapes footplate (Austin B/D).", "Prosthesis"),
            VisualFlashcard("fc4", "In Austin's classification, what is Type A?", "Malleus handle present (M+) and Stapes suprastructure present (S+) — most common defect.", "Austin")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("rq1", "Why is Wullstein Type V tympanoplasty considered obsolete today?", "Because creating a fenestra in the lateral semicircular canal carries high risk of labyrinthitis/SNHL and leaves a positive fistula test; stapedotomy or bone-anchored hearing aids replaced it.", "Think inner ear canal"),
            VisualRecallQuestion("rq2", "List two advantages of Underlay over Overlay myringoplasty.", "Avoids anterior sulcus blunting, prevents lateralization of the graft, and eliminates risk of epithelial pearl (cholesteatoma) formation.", "Compare graft plane")
        ),
        textbookReference = "P.L. Dhingra & Shruti Dhingra — Diseases of Ear, Nose and Throat (8th Ed.), Tympanoplasty & Reconstructive Ear Surgery",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 2. ENT — Tympanic Membrane Anatomy
    // -------------------------------------------------------------------------
    private fun entTympanicMembranePackage() = VisualStudioTopicPackage(
        packageId = "vls_ent_tympanic_membrane",
        subjectId = "subj_ent",
        subjectName = "Otorhinolaryngology (ENT)",
        chapterId = "vls_ch_ent_ear",
        chapterTitle = "Anatomy of Ear",
        topicId = "vls_top_ent_tm",
        topicTitle = "Tympanic Membrane — Landmarks, Layers & Nerve Supply",
        linkedQuestionText = "Describe the otoscopic landmarks, histological layers, blood supply, and nerve supply of the Tympanic Membrane.",
        easyExplanationSummary = "The tympanic membrane (eardrum) is a pearly-grey, semi-transparent, obliquely placed partition separating the external acoustic meatus from the middle ear. Divided into the small upper Pars Flaccida (Shrapnell's membrane) and large lower Pars Tensa, it converts sound waves into mechanical vibrations.",
        keyConcepts = listOf(
            "Three histological layers: outer stratified squamous epithelium (ectoderm), middle fibrous layer (mesoderm — absent in pars flaccida!), inner mucosal layer (endoderm).",
            "Cone of light is always seen in the ANTEROINFERIOR quadrant (5 o'clock in right ear, 7 o'clock in left ear).",
            "Myringotomy for ASOM is performed in the POSTEROINFERIOR quadrant (safest away from ossicles & chorda tympani); grommet insertion is in the anteroinferior quadrant.",
            "Lateral surface sensory supply: Auriculotemporal nerve (V3) + Arnold's nerve (auricular branch of Vagus X); Medial surface: Jacobson's nerve (tympanic branch of Glossopharyngeal IX)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Pars Flaccida (Shrapnell's membrane)", "Small triangular lax area above the lateral process of malleus; lacks the middle fibrous layer, making it prone to retraction pockets and primary acquired cholesteatoma."),
            VisualTermExplanation("Umbo", "Central point of maximum concavity at the tip of the handle of malleus."),
            VisualTermExplanation("Annulus Tympanicus", "Thickened fibrocartilaginous ring fitting Pars Tensa into the tympanic sulcus (deficient superiorly at Notch of Rivinus).")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_ent_tm_right",
                title = "Right Tympanic Membrane — Otoscopic View & Quadrants",
                caption = "Original labelled schematic of the right eardrum showing the 4 quadrants, malleus handle, umbo, and 5 o'clock cone of light.",
                diagramType = "ANATOMY_SCHEMATIC",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 340">
                      <rect width="640" height="340" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="28" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Right Tympanic Membrane — Otoscopic Landmarks</text>

                      <!-- Outer drum -->
                      <ellipse cx="240" cy="182" rx="108" ry="116" fill="#F2F0EA" stroke="#1B365D" stroke-width="3"/>
                      <!-- Pars Flaccida -->
                      <path d="M188,88 Q240,68 292,88 L244,126 Z" fill="#FAF0DC" stroke="#9A6623" stroke-width="1.8"/>
                      <!-- Quadrant dashed axes -->
                      <line x1="240" y1="68" x2="240" y2="296" stroke="#8C96A6" stroke-width="1.2" stroke-dasharray="4 4"/>
                      <line x1="134" y1="184" x2="346" y2="184" stroke="#8C96A6" stroke-width="1.2" stroke-dasharray="4 4"/>
                      <!-- Handle of Malleus + Lateral Process + Umbo -->
                      <circle cx="244" cy="126" r="6" fill="#1B365D"/>
                      <line x1="244" y1="126" x2="238" y2="186" stroke="#1B365D" stroke-width="6" stroke-linecap="round"/>
                      <circle cx="238" cy="186" r="5" fill="#9F2B2B"/>
                      <!-- Cone of Light (Anteroinferior — Right Ear 5 o'clock) -->
                      <polygon points="238,186 286,262 316,238" fill="#F5D78E" fill-opacity="0.72" stroke="#9A6623" stroke-width="1.4"/>

                      <!-- Quadrant labels -->
                      <text x="184" y="150" text-anchor="middle" font-size="11" font-weight="700" fill="#565E6D">PS</text>
                      <text x="294" y="150" text-anchor="middle" font-size="11" font-weight="700" fill="#565E6D">AS</text>
                      <text x="184" y="232" text-anchor="middle" font-size="11" font-weight="700" fill="#1D6A5B">PI (Myringotomy)</text>
                      <text x="292" y="220" text-anchor="middle" font-size="11" font-weight="700" fill="#9A6623">AI</text>

                      <!-- Callout leader lines -->
                      <line x1="265" y1="86" x2="395" y2="76" stroke="#9A6623" stroke-width="1.4"/>
                      <text x="402" y="80" font-size="12" font-weight="700" fill="#9A6623">1. Pars Flaccida (Shrapnell's)</text>

                      <line x1="250" y1="126" x2="395" y2="118" stroke="#1B365D" stroke-width="1.4"/>
                      <text x="402" y="122" font-size="12" font-weight="700" fill="#1B365D">2. Lateral Process of Malleus</text>

                      <line x1="242" y1="158" x2="395" y2="162" stroke="#1B365D" stroke-width="1.4"/>
                      <text x="402" y="166" font-size="12" font-weight="700" fill="#1B365D">3. Handle of Malleus</text>

                      <line x1="242" y1="186" x2="395" y2="206" stroke="#9F2B2B" stroke-width="1.4"/>
                      <text x="402" y="210" font-size="12" font-weight="700" fill="#9F2B2B">4. Umbo (max. concavity)</text>

                      <line x1="296" y1="250" x2="395" y2="252" stroke="#9A6623" stroke-width="1.4"/>
                      <text x="402" y="256" font-size="12" font-weight="700" fill="#9A6623">5. Cone of Light (AI — 5 o'clock)</text>

                      <line x1="168" y1="262" x2="395" y2="296" stroke="#1D6A5B" stroke-width="1.4"/>
                      <text x="402" y="300" font-size="12" font-weight="700" fill="#1D6A5B">6. Safe Myringotomy Site (PI)</text>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("1", "Pars Flaccida", "Upper triangular lax area lacking middle fibrous layer."),
                    VisualDiagramLabel("2", "Lateral Process of Malleus", "Anchor for anterior and posterior malleolar folds."),
                    VisualDiagramLabel("3", "Handle of Malleus", "Runs downwards and backwards to the umbo."),
                    VisualDiagramLabel("4", "Umbo", "Tip of malleus handle; point of maximal concavity."),
                    VisualDiagramLabel("5", "Cone of Light (AI)", "Light reflex in anteroinferior quadrant (5 o'clock Right, 7 o'clock Left)."),
                    VisualDiagramLabel("6", "Posteroinferior Quadrant", "Safest quadrant for emergency myringotomy in ASOM.")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_ent_tm_nerve",
                title = "Sensory Nerve Supply & Referred Otalgia Pathway",
                subtitle = "Why toothache, tonsillitis, or laryngeal carcinoma causes ear pain",
                steps = listOf(
                    VisualFlowStep("n1", "Outer Surface Anterior Half", "Supplied by Auriculotemporal nerve (CN V3) → Referred pain from TMJ, carious molars, tongue.", "CN V3"),
                    VisualFlowStep("n2", "Outer Surface Posterior Half", "Supplied by Arnold's nerve (Auricular branch of CN X) → Cough reflex on ear syringing; pain from pyriform fossa Ca.", "CN X"),
                    VisualFlowStep("n3", "Inner (Medial) Mucosal Surface", "Supplied by Jacobson's nerve (Tympanic branch of CN IX) → Referred pain from acute tonsillitis / post-tonsillectomy.", "CN IX")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_tm_parts",
                title = "Pars Tensa vs Pars Flaccida",
                headers = listOf("Feature", "Pars Tensa", "Pars Flaccida (Shrapnell's)"),
                rows = listOf(
                    listOf("Location", "Forms bulk of TM below malleolar folds", "Small triangular area above lateral process of malleus"),
                    listOf("Middle Fibrous Layer", "Present (outer radiating + inner circular)", "Absent (only loose connective tissue)"),
                    listOf("Annulus Tympanicus", "Present around periphery", "Absent (Notch of Rivinus)"),
                    listOf("Clinical Significance", "Safe (tubotympanic) central perforations", "Attic retraction pockets → Primary acquired cholesteatoma")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("TM Nerve Supply", "V3 + X Outside, IX Inside", "Auriculotemporal (V3) & Arnold (X) laterally; Jacobson's (IX) medially."),
                VisualMnemonic("Cone of Light Clock", "Right 5, Left 7", "Anteroinferior quadrant points toward the nose on both sides.")
            ),
            memoryHooks = listOf(
                "Dimensions of TM: 9–10 mm tall × 8–9 mm wide; thickness ~0.1 mm; angle 55° to floor of EAC.",
                "ASOM Myringotomy → Posteroinferior (J-shaped); Grommet for OME → Anteroinferior (radial)."
            ),
            examKeywords = listOf("Pars Tensa", "Pars Flaccida", "Umbo", "Cone of Light", "Notch of Rivinus", "Arnold's Nerve", "Jacobson's Nerve")
        ),
        clinicalSummary = "Accurate otoscopic orientation of tympanic membrane quadrants immediately differentiates safe central perforations from unsafe attic cholesteatoma and guides safe myringotomy without injuring the incudostapedial joint.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Post-Tonsillectomy Earache with Normal Eardrum",
                vignette = "A 14-year-old complains of severe right ear pain 3 days after tonsillectomy; otoscopy shows a completely normal pearly-grey drum with bright 5 o'clock cone of light.",
                bedsideClue = "Referred otalgia via Glossopharyngeal nerve (CN IX — tonsillar branch to Jacobson's tympanic branch).",
                clinicalAction = "Reassure, optimize analgesia and hydration; avoid unnecessary ear drops."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Describe the anatomy, histological layers, blood supply, and nerve supply of the Tympanic Membrane.",
            twoMarkAnswer = "**Layers:** Outer stratified squamous epithelium, middle fibrous layer (radiating + circular; absent in pars flaccida), inner mucosal layer.\n**Nerve Supply:** Lateral — Auriculotemporal (V3) + Arnold's nerve (X); Medial — Jacobson's nerve (IX).",
            fiveMarkAnswer = "1. **Introduction:** Oblique (55°), oval, pearly-grey membrane (9–10 × 8–9 mm) separating EAC from middle ear.\n2. **Parts:** Pars tensa (taut, bordered by annulus) and Pars flaccida (Shrapnell's membrane above malleolar folds at Notch of Rivinus).\n3. **Landmarks:** Handle of malleus, lateral process, umbo, anteroinferior cone of light.\n4. **Histology:** 3 layers (ectodermal epithelium, mesodermal fibrous layer absent in pars flaccida, endodermal mucosa).\n5. **Blood & Nerve Supply:** Outer — Deep auricular artery; Inner — Anterior tympanic & stylomastoid arteries. Nerves: V3 + X laterally; IX medially.",
            tenMarkAnswer = "1. **Overview & Dimensions:** Pearly-grey, translucent, oval membrane (9–10 mm × 8–9 mm, ~0.1 mm thick) angled at 55° to the EAC floor.\n2. **Subdivisions & Otoscopic Landmarks:** Pars tensa with annulus tympanicus, Pars flaccida (Shrapnell's membrane) at Notch of Rivinus, anterior/posterior malleolar folds, lateral process & handle of malleus, umbo, and anteroinferior cone of light (5 o'clock right, 7 o'clock left).\n3. **Four Quadrants & Surgical Importance:** Posterosuperior (overlies incudostapedial joint & chorda tympani — avoid incision), Posteroinferior (myringotomy in ASOM), Anteroinferior (grommet insertion in OME).\n4. **Histological Layers & Embryology:** Outer stratified squamous (1st ectodermal cleft), middle fibrous (mesoderm — radial + circular; absent in pars flaccida), inner cuboidal/columnar mucosa (1st endodermal pouch).\n5. **Vascular & Lymphatic Drainage:** Deep auricular artery (outer), anterior tympanic & stylomastoid arteries (inner); drains to preauricular, postauricular, and retropharyngeal nodes.\n6. **Nerve Supply & Clinical Correlations:** Lateral (V3 auriculotemporal + X Arnold's nerve), Medial (IX Jacobson's nerve) explaining referred otalgia and ear-syringing cough reflex.",
            examinerTip = "Draw the Right Tympanic Membrane circle with 4 quadrants and label the 5 o'clock cone of light clearly."
        ),
        flashcards = listOf(
            VisualFlashcard("tm_f1", "Which histological layer is absent in Pars Flaccida?", "Middle fibrous layer (predisposing it to retraction pockets and cholesteatoma).", "Histology"),
            VisualFlashcard("tm_f2", "Why does ear syringing trigger coughing in some patients?", "Stimulation of Arnold's nerve (auricular branch of Vagus — CN X) supplying the posterior TM/EAC.", "Clinical")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("tm_r1", "Which quadrant is avoided during myringotomy and why?", "Posterosuperior quadrant — because the incudostapedial joint, stapes, and chorda tympani lie immediately deep to it.", "Think ossicles")
        ),
        textbookReference = "P.L. Dhingra — Diseases of Ear, Nose and Throat, Chapter 1: Anatomy of Ear",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 3. OPHTHALMOLOGY — Visual Pathway & Visual Field Defects
    // -------------------------------------------------------------------------
    private fun ophthVisualPathwayPackage() = VisualStudioTopicPackage(
        packageId = "vls_ophth_visual_pathway",
        subjectId = "subj_ophth",
        subjectName = "Ophthalmology",
        chapterId = "vls_ch_ophth_neuro",
        chapterTitle = "Neuro-Ophthalmology",
        topicId = "vls_top_ophth_pathway",
        topicTitle = "Visual Pathway & Localization of Visual Field Defects",
        linkedQuestionText = "Trace the Visual Pathway with a neat labelled diagram and describe the visual field defects produced by lesions at each anatomical level.",
        easyExplanationSummary = "Light enters both eyes and projects inverted onto the retina. Nasal retinal fibers (carrying temporal visual fields) decussate at the optic chiasm, while temporal retinal fibers stay ipsilateral. Thus, any lesion BEFORE the chiasm affects one eye, AT the chiasm causes bitemporal hemianopia, and BEHIND the chiasm causes contralateral homonymous hemianopia.",
        keyConcepts = listOf(
            "3-neuron pathway: 1st order = Bipolar cells, 2nd order = Retinal Ganglion cells (optic nerve → chiasm → optic tract → LGB), 3rd order = LGB neurons (optic radiation → Area 17).",
            "Nasal fibers cross at the optic chiasm → pituitary adenoma compressing central chiasm causes Bitemporal Hemianopia.",
            "Temporal lobe (Meyer's loop — inferior fibers) lesion → Contralateral Superior Quadrantanopia ('Pie in the sky').",
            "Parietal lobe (Baum's loop — superior fibers) lesion → Contralateral Inferior Quadrantanopia ('Pie on the floor').",
            "Occipital pole (PCA infarct) lesion → Contralateral Homonymous Hemianopia with Macular Sparing (dual MCA + PCA supply)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Homonymous Hemianopia", "Loss of the same side (right or left) of the visual field in BOTH eyes — localizes lesion posterior to the optic chiasm."),
            VisualTermExplanation("Congruity", "How identically shaped the field defects are in both eyes; congruity increases as lesions move posteriorly toward the occipital cortex."),
            VisualTermExplanation("Macular Sparing", "Preservation of central 5° vision in occipital PCA strokes due to collateral blood supply to the occipital pole from the Middle Cerebral Artery (MCA).")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_ophth_visual_pathway",
                title = "Visual Pathway & Lesion-to-Field-Defect Map",
                caption = "Original labelled neuro-ophthalmology schematic mapping lesions 1–6 to their classic perimetry defects.",
                diagramType = "PATHWAY",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 380">
                      <rect width="640" height="380" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="26" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Visual Pathway &amp; Visual Field Defects</text>

                      <!-- Left & Right Eyes -->
                      <circle cx="155" cy="70" r="24" fill="#FFFFFF" stroke="#1B365D" stroke-width="2.2"/>
                      <circle cx="285" cy="70" r="24" fill="#FFFFFF" stroke="#1B365D" stroke-width="2.2"/>
                      <text x="155" y="74" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">Left Eye</text>
                      <text x="285" y="74" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">Right Eye</text>

                      <!-- Optic Nerves -->
                      <line x1="155" y1="94" x2="202" y2="146" stroke="#1B365D" stroke-width="3"/>
                      <line x1="285" y1="94" x2="238" y2="146" stroke="#1D6A5B" stroke-width="3"/>
                      <!-- Chiasm Crossing -->
                      <rect x="195" y="142" width="50" height="22" rx="8" fill="#FAF0DC" stroke="#9A6623" stroke-width="1.8"/>
                      <text x="220" y="157" text-anchor="middle" font-size="9.5" font-weight="700" fill="#9A6623">Chiasm</text>

                      <!-- Optic Tracts -->
                      <line x1="202" y1="164" x2="155" y2="216" stroke="#1B365D" stroke-width="3"/>
                      <line x1="238" y1="164" x2="285" y2="216" stroke="#1D6A5B" stroke-width="3"/>

                      <!-- LGB -->
                      <ellipse cx="155" cy="224" rx="22" ry="11" fill="#E7EEF7" stroke="#1B365D" stroke-width="1.8"/>
                      <text x="155" y="228" text-anchor="middle" font-size="9.5" font-weight="700" fill="#1B365D">LGB</text>
                      <ellipse cx="285" cy="224" rx="22" ry="11" fill="#E2F2EE" stroke="#1D6A5B" stroke-width="1.8"/>
                      <text x="285" y="228" text-anchor="middle" font-size="9.5" font-weight="700" fill="#1D6A5B">LGB</text>

                      <!-- Optic Radiations (Meyer's & Baum's loops) -->
                      <path d="M155,235 Q116,278 168,324" fill="none" stroke="#1B365D" stroke-width="2.6"/>
                      <path d="M155,235 Q180,278 178,324" fill="none" stroke="#9A6623" stroke-width="2" stroke-dasharray="4 3"/>
                      <path d="M285,235 Q324,278 272,324" fill="none" stroke="#1D6A5B" stroke-width="2.6"/>
                      <path d="M285,235 Q260,278 262,324" fill="none" stroke="#9A6623" stroke-width="2" stroke-dasharray="4 3"/>

                      <!-- Visual Cortex -->
                      <rect x="132" y="324" width="176" height="32" rx="10" fill="#1B365D"/>
                      <text x="220" y="344" text-anchor="middle" font-size="11" font-weight="700" fill="#FFFFFF">Visual Cortex (Area 17)</text>

                      <!-- Lesion Number Markers -->
                      <circle cx="174" cy="116" r="10" fill="#9F2B2B"/><text x="174" y="120" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">1</text>
                      <circle cx="220" cy="153" r="10" fill="#9F2B2B"/><text x="220" y="157" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">2</text>
                      <circle cx="176" cy="190" r="10" fill="#9F2B2B"/><text x="176" y="194" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">3</text>
                      <circle cx="128" cy="274" r="10" fill="#9F2B2B"/><text x="128" y="278" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">4</text>
                      <circle cx="172" cy="278" r="10" fill="#9F2B2B"/><text x="172" y="282" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">5</text>
                      <circle cx="172" cy="340" r="10" fill="#9F2B2B"/><text x="172" y="344" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">6</text>

                      <!-- Right Legend Box -->
                      <rect x="356" y="50" width="266" height="306" rx="12" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                      <text x="489" y="72" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">Lesion Site → Field Defect</text>
                      <text x="370" y="102" font-size="11.5" font-weight="700" fill="#9F2B2B">1. Left Optic Nerve</text>
                      <text x="382" y="117" font-size="10.5" fill="#464E5D">Total ipsilateral blindness + RAPD</text>
                      <text x="370" y="144" font-size="11.5" font-weight="700" fill="#9F2B2B">2. Central Optic Chiasm</text>
                      <text x="382" y="159" font-size="10.5" fill="#464E5D">Bitemporal hemianopia (Pituitary)</text>
                      <text x="370" y="186" font-size="11.5" font-weight="700" fill="#9F2B2B">3. Left Optic Tract</text>
                      <text x="382" y="201" font-size="10.5" fill="#464E5D">Incongruous Rt homonymous hemianopia</text>
                      <text x="370" y="228" font-size="11.5" font-weight="700" fill="#9F2B2B">4. Temporal (Meyer's Loop)</text>
                      <text x="382" y="243" font-size="10.5" fill="#464E5D">Rt Superior quadrantanopia (Pie in sky)</text>
                      <text x="370" y="270" font-size="11.5" font-weight="700" fill="#9F2B2B">5. Parietal (Baum's Loop)</text>
                      <text x="382" y="285" font-size="10.5" fill="#464E5D">Rt Inferior quadrantanopia (Pie on floor)</text>
                      <text x="370" y="312" font-size="11.5" font-weight="700" fill="#9F2B2B">6. Left Visual Cortex (PCA)</text>
                      <text x="382" y="327" font-size="10.5" fill="#464E5D">Congruous Rt HH + Macular Sparing</text>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("1", "Optic Nerve Lesion", "Ipsilateral monocular blindness with absent direct light reflex & RAPD."),
                    VisualDiagramLabel("2", "Central Chiasmal Lesion", "Bitemporal hemianopia (pituitary adenoma compresses inferior crossing fibers first)."),
                    VisualDiagramLabel("3", "Optic Tract Lesion", "Incongruous contralateral homonymous hemianopia + Wernicke's hemianopic pupil."),
                    VisualDiagramLabel("4", "Meyer's Loop (Temporal)", "Contralateral superior quadrantanopia ('Pie in the sky')."),
                    VisualDiagramLabel("5", "Baum's Loop (Parietal)", "Contralateral inferior quadrantanopia ('Pie on the floor')."),
                    VisualDiagramLabel("6", "Occipital Cortex (Area 17)", "Congruous contralateral homonymous hemianopia with macular sparing & normal pupillary reflex.")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_ophth_pathway_seq",
                title = "6-Station Anatomical Sequence of Visual Pathway",
                subtitle = "From photoreceptors to primary visual cortex",
                steps = listOf(
                    VisualFlowStep("vp1", "Retina (Photoreceptors → Bipolar → Ganglion)", "Rods & cones synapse on bipolar (1st order) and retinal ganglion cells (2nd order).", "Station 1"),
                    VisualFlowStep("vp2", "Optic Nerve (CN II)", "Axons of ganglion cells exit via optic disc (4 parts: intraocular, intraorbital, intracanalicular, intracranial).", "Pre-Chiasm"),
                    VisualFlowStep("vp3", "Optic Chiasm", "Nasal retinal fibers decussate; temporal fibers continue ipsilaterally.", "Decussation"),
                    VisualFlowStep("vp4", "Optic Tract → Lateral Geniculate Body (LGB)", "Pupillary fibers leave BEFORE LGB (to pretectal nucleus); visual fibers synapse in 6-layered LGB.", "Relay"),
                    VisualFlowStep("vp5", "Optic Radiation (Geniculocalcarine Tract)", "Inferior fibers sweep through Temporal lobe (Meyer's loop); superior fibers pass through Parietal lobe.", "3rd Order"),
                    VisualFlowStep("vp6", "Primary Visual Cortex (Brodmann Area 17)", "Calcarine sulcus of occipital lobe; macula represented posteriorly with dual PCA + MCA supply.", "Cortex")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_visual_lesions",
                title = "Rapid Localization of Visual Field Defects",
                headers = listOf("Lesion Level", "Field Defect", "Pupillary Reflex", "Classic Cause"),
                rows = listOf(
                    listOf("Optic Nerve", "Ipsilateral monocular blindness", "Absent direct / RAPD", "Optic neuritis, trauma"),
                    listOf("Optic Chiasm (Central)", "Bitemporal hemianopia", "Wernicke's hemianopic pupil", "Pituitary adenoma, craniopharyngioma"),
                    listOf("Optic Tract", "Incongruous contralateral HH", "Wernicke's hemianopic pupil", "Demyelination, aneurysm"),
                    listOf("Temporal Lobe (Meyer's)", "Contralateral superior quadrantanopia", "Normal", "Temporal lobe tumor / infarct"),
                    listOf("Parietal Lobe", "Contralateral inferior quadrantanopia", "Normal", "Parietal MCA stroke"),
                    listOf("Occipital Cortex", "Congruous HH + Macular sparing", "Normal", "PCA occlusion")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("Meyer's vs Parietal", "PITS — Parietal Inferior, Temporal Superior", "Temporal (Meyer's) = Pie in the Sky; Parietal = Pie on the Floor."),
                VisualMnemonic("LGB Layers", "1–2 Magnocellular, 3–6 Parvocellular", "Layers 1,4,6 receive Contralateral eye; 2,3,5 receive Ipsilateral eye.")
            ),
            memoryHooks = listOf(
                "Pupillary reflex stays NORMAL in all retrogeniculate (optic radiation & occipital cortex) lesions!",
                "Pituitary adenoma compresses chiasm from BELOW → bitemporal SUPERIOR quadrantanopia first; Craniopharyngioma from ABOVE → bitemporal INFERIOR first."
            ),
            examKeywords = listOf("Decussation", "Bitemporal Hemianopia", "Meyer's Loop", "Congruity", "Macular Sparing", "Wernicke's Hemianopic Pupil", "Area 17")
        ),
        clinicalSummary = "Bedside confrontation perimetry lets a clinician localize brain tumors, pituitary adenomas, and posterior circulation strokes within minutes before neuroimaging.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Bumping into Doorframes on Both Sides",
                vignette = "A 38-year-old woman with galactorrhoea and amenorrhoea reports bumping into objects on both sides while walking.",
                bedsideClue = "Bitemporal hemianopia + hyperprolactinaemia localizes to a pituitary macroadenoma compressing the central optic chiasm.",
                clinicalAction = "Order Humphrey visual field perimetry, serum prolactin, and MRI brain (sellar protocol)."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Describe the Visual Pathway with a labelled diagram and state the visual field defects at each level.",
            twoMarkAnswer = "**Sequence:** Retina → Optic nerve → Optic chiasm (nasal fibers cross) → Optic tract → Lateral Geniculate Body → Optic radiation → Visual cortex (Area 17).\n**Classic Defects:** Chiasm = Bitemporal hemianopia; Occipital cortex = Congruous contralateral homonymous hemianopia with macular sparing.",
            fiveMarkAnswer = "1. **Neuronal Organization:** 1st order (bipolar cells), 2nd order (ganglion cells → LGB), 3rd order (LGB → calcarine cortex).\n2. **Course:** Optic nerve → Optic chiasm (nasal decussation; Willebrand's knee) → Optic tract → LGB (6 layers) → Optic radiation (Meyer's temporal loop + parietal fibers) → Area 17.\n3. **Lesions & Defects:** Optic nerve (ipsilateral blindness), Chiasm (bitemporal hemianopia), Optic tract (incongruous contralateral HH), Temporal lobe (pie in the sky), Parietal lobe (pie on the floor), Occipital cortex (congruous HH with macular sparing).",
            tenMarkAnswer = "1. **Introduction & 3-Neuron Relay:** Detail photoreceptors, bipolar cells (1st order), retinal ganglion cells (2nd order), and geniculocalcarine neurons (3rd order).\n2. **Anatomical Course (6 Stations):** Retina → Optic nerve (4 segments) → Optic chiasm (decussation of nasal retinal fibers) → Optic tract (pupillary fibers branch off before LGB) → LGB (6-layered relay: 1,4,6 contralateral; 2,3,5 ipsilateral) → Optic radiation (Meyer's loop inferiorly, Baum's loop superiorly) → Primary visual cortex (Area 17 along calcarine fissure; macular representation at occipital pole).\n3. **Vascular Supply & Macular Sparing:** Dual PCA + MCA collateral supply at occipital pole.\n4. **Lesion Localization Table (Levels 1–6):** Describe exact field defect, congruity progression, pupillary light reflex status (RAPD vs Wernicke's hemianopic pupil vs spared retrogeniculate reflex), and clinical etiology for each level.",
            examinerTip = "Always mention pupillary reflex status alongside field defects — examiners love seeing that retrogeniculate lesions spare the light reflex."
        ),
        flashcards = listOf(
            VisualFlashcard("op_vp1", "Why does PCA occlusion spare central macular vision?", "The occipital pole (macular cortex) receives dual blood supply from both PCA and MCA collaterals.", "Vascular"),
            VisualFlashcard("op_vp2", "What visual field defect occurs in a left temporal lobe (Meyer's loop) lesion?", "Right superior homonymous quadrantanopia ('Pie in the sky').", "Localization")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("op_vpr1", "How does a pituitary adenoma field defect start differently from a craniopharyngioma?", "Pituitary adenoma presses chiasm from below (inferior nasal fibers) → starts as bitemporal superior quadrantanopia; craniopharyngioma presses from above → starts as bitemporal inferior quadrantanopia.", "Direction of compression")
        ),
        textbookReference = "A.K. Khurana — Comprehensive Ophthalmology, Chapter: Neuro-Ophthalmology",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 4. OPHTHALMOLOGY — Primary Angle-Closure Glaucoma (PACG)
    // -------------------------------------------------------------------------
    private fun ophthAngleClosureGlaucomaPackage() = VisualStudioTopicPackage(
        packageId = "vls_ophth_pacg",
        subjectId = "subj_ophth",
        subjectName = "Ophthalmology",
        chapterId = "vls_ch_ophth_glaucoma",
        chapterTitle = "Glaucoma",
        topicId = "vls_top_ophth_pacg",
        topicTitle = "Primary Angle-Closure Glaucoma (PACG) — Pupillary Block & Emergency Protocol",
        linkedQuestionText = "Describe the etiopathogenesis, clinical features, and emergency management of Acute Congestive Angle-Closure Glaucoma.",
        easyExplanationSummary = "Acute Primary Angle-Closure Glaucoma is an ophthalmic emergency caused by sudden obstruction of aqueous humour drainage at the iridocorneal angle. In a small hypermetropic eye with a shallow anterior chamber, mid-dilation of the pupil traps aqueous behind the iris (pupillary block), bowing the peripheral iris forward (iris bombé) to shut the trabecular meshwork and spike IOP to 40–70 mmHg.",
        keyConcepts = listOf(
            "Predisposed eye: Small axial length (hypermetropia), shallow anterior chamber, thick anteriorly positioned lens, older females.",
            "Trigger: Dim lighting (movie theatre), stress, or mydriatic/anticholinergic drugs causing mid-dilated pupil.",
            "Classic signs: Stony hard eyeball, steamy/oedematous cornea, mid-dilated vertically oval non-reacting pupil, circumcorneal congestion.",
            "NEVER start topical Pilocarpine while IOP > 40–50 mmHg (ischaemic pupillary sphincter won't respond) — lower IOP FIRST with IV Mannitol + Acetazolamide!",
            "Definitive treatment: Nd:YAG Laser Peripheral Iridotomy (LPI) in BOTH eyes (therapeutic in affected, prophylactic in fellow eye)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Pupillary Block", "Functional apposition between posterior iris surface and anterior lens capsule trapping aqueous in posterior chamber."),
            VisualTermExplanation("Iris Bombé", "Forward ballooning of peripheral iris caused by rising posterior chamber pressure, closing the drainage angle."),
            VisualTermExplanation("Glaukomflecken", "Pathognomonic anterior subcapsular lens opacities caused by ischaemic necrosis during an acute IOP spike.")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_ophth_pacg",
                title = "Pupillary Block & Iris Bombé Mechanism in Acute PACG",
                caption = "Original cross-section schematic comparing normal aqueous outflow vs acute angle closure.",
                diagramType = "ANATOMY_SCHEMATIC",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 320">
                      <rect width="640" height="320" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="26" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Acute PACG — Pupillary Block &amp; Angle Closure</text>

                      <!-- Normal Eye Panel -->
                      <g transform="translate(20,44)">
                        <rect width="286" height="254" rx="12" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                        <text x="143" y="22" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1D6A5B">Normal Open Angle</text>
                        <path d="M50,155 Q143,48 236,155" fill="#E7EEF7" stroke="#1B365D" stroke-width="3"/>
                        <ellipse cx="143" cy="182" rx="64" ry="26" fill="#FAF0DC" stroke="#9A6623" stroke-width="2"/>
                        <line x1="56" y1="152" x2="115" y2="152" stroke="#1D6A5B" stroke-width="6" stroke-linecap="round"/>
                        <line x1="171" y1="152" x2="230" y2="152" stroke="#1D6A5B" stroke-width="6" stroke-linecap="round"/>
                        <path d="M90,170 Q118,162 128,136 Q104,126 68,144" fill="none" stroke="#1D6A5B" stroke-width="2" stroke-dasharray="4 3"/>
                        <text x="143" y="102" text-anchor="middle" font-size="10.5" font-weight="600" fill="#1B365D">Deep Anterior Chamber</text>
                        <text x="143" y="232" text-anchor="middle" font-size="10.5" fill="#1D6A5B">Aqueous drains freely via Trabecular Meshwork</text>
                      </g>

                      <!-- PACG Eye Panel -->
                      <g transform="translate(334,44)">
                        <rect width="286" height="254" rx="12" fill="#FFFFFF" stroke="#9F2B2B" stroke-width="1.4"/>
                        <text x="143" y="22" text-anchor="middle" font-size="12.5" font-weight="700" fill="#9F2B2B">Acute PACG (Pupillary Block)</text>
                        <path d="M50,155 Q143,72 236,155" fill="#FAEAEA" stroke="#9F2B2B" stroke-width="3"/>
                        <ellipse cx="143" cy="170" rx="68" ry="28" fill="#FAF0DC" stroke="#9A6623" stroke-width="2"/>
                        <!-- Bowed Iris Bombé touching cornea angle -->
                        <path d="M54,148 Q84,116 116,144" fill="none" stroke="#9F2B2B" stroke-width="6" stroke-linecap="round"/>
                        <path d="M170,144 Q202,116 232,148" fill="none" stroke="#9F2B2B" stroke-width="6" stroke-linecap="round"/>
                        <circle cx="116" cy="146" r="5" fill="#1B365D"/>
                        <text x="143" y="96" text-anchor="middle" font-size="10.5" font-weight="700" fill="#9F2B2B">Shallow AC + Closed Angle</text>
                        <text x="143" y="128" text-anchor="middle" font-size="9.5" font-weight="700" fill="#1B365D">Iris Bombé &amp; Pupillary Block</text>
                        <text x="143" y="222" text-anchor="middle" font-size="10.5" font-weight="700" fill="#9F2B2B">IOP Spikes 40–70 mmHg (Emergency!)</text>
                        <text x="143" y="238" text-anchor="middle" font-size="9.5" fill="#565E6D">Definitive: Bilateral Nd:YAG Laser PI</text>
                      </g>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("1", "Pupillary Block", "Lens–iris contact traps aqueous in posterior chamber."),
                    VisualDiagramLabel("2", "Iris Bombé", "Peripheral iris bows forward blocking trabecular meshwork."),
                    VisualDiagramLabel("3", "Nd:YAG Laser PI", "Creates bypass hole in peripheral iris equalizing anterior & posterior chamber pressures.")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_ophth_pacg_mgmt",
                title = "Emergency Step-Wise Management of Acute PACG",
                subtitle = "Exact pharmacological sequence to save vision",
                steps = listOf(
                    VisualFlowStep("g1", "Step 1: Rapid Systemic IOP Reduction", "IV Mannitol 20% (1–1.5 g/kg over 30–45 min) + Oral/IV Acetazolamide 500 mg stat (then 250 mg QID).", "Emergency"),
                    VisualFlowStep("g2", "Step 2: Topical Aqueous Suppressants & Steroid", "Topical Timolol 0.5% + Brimonidine + Prednisolone acetate 1% (reduces inflammation) + Analgesic/antiemetic.", "First-Line"),
                    VisualFlowStep("g3", "Step 3: Topical Pilocarpine 2% ONLY After IOP Drops", "Start Pilocarpine 2% once IOP < 40 mmHg so sphincter responds and pulls iris out of angle.", "Crucial Rule"),
                    VisualFlowStep("g4", "Step 4: Definitive Bilateral Nd:YAG Laser PI", "Perform Laser Peripheral Iridotomy in affected eye once cornea clears + prophylactic LPI in fellow eye.", "Definitive")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_pacg_vs_poag",
                title = "Acute PACG vs Primary Open-Angle Glaucoma (POAG)",
                headers = listOf("Feature", "Acute PACG", "POAG"),
                rows = listOf(
                    listOf("Onset & Pain", "Sudden severe ocular pain, headache, vomiting", "Insidious, painless ('silent thief of sight')"),
                    listOf("Anterior Chamber", "Shallow, closed angle on gonioscopy", "Normal depth, open angle"),
                    listOf("Pupil & Cornea", "Mid-dilated vertically oval pupil; oedematous cornea", "Normal pupil; clear cornea"),
                    listOf("Definitive Treatment", "Emergency IOP lowering → Bilateral Nd:YAG LPI", "Prostaglandin analogues (Latanoprost) / Trabeculectomy")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("Acute PACG Signs", "S-S-M-C-G", "Stony hard eye, Steamy cornea, Mid-dilated oval pupil, Circumcorneal congestion, Glaukomflecken"),
                VisualMnemonic("Vogt's Triad", "G-I-P", "Glaukomflecken + Iris sector atrophy + Pigment on corneal endothelium (past acute attack)")
            ),
            memoryHooks = listOf(
                "Colored haloes around lights (early morning/evening) due to corneal epithelial oedema.",
                "NEVER forget prophylactic Laser PI in the fellow eye (50% risk of attack within 5 years)."
            ),
            examKeywords = listOf("Pupillary Block", "Iris Bombé", "Stony Hard Eye", "Vogt's Triad", "IV Mannitol", "Acetazolamide", "Pilocarpine <40 mmHg", "Bilateral Nd:YAG LPI")
        ),
        clinicalSummary = "Patients with acute PACG frequently present to casualty with severe unilateral headache and vomiting—misdiagnosing it as migraine or acute abdomen delays IOP lowering and causes irreversible optic nerve blindness.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Post-Movie Theatre Red Eye & Vomiting",
                vignette = "A 58-year-old hypermetropic woman develops severe right eye pain, blurred vision with rainbow haloes, and vomiting after watching a movie in a dark hall.",
                bedsideClue = "Stony hard globe on digital palpation + steamy cornea + mid-dilated vertically oval non-reacting pupil.",
                clinicalAction = "Admit immediately: IV Mannitol 20% + IV/oral Acetazolamide 500 mg → Pilocarpine once IOP falls → Bilateral Nd:YAG LPI."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Describe etiopathogenesis, clinical features, and management of Acute Primary Angle-Closure Glaucoma.",
            twoMarkAnswer = "**Pathogenesis:** Pupillary block in a shallow-AC hypermetropic eye causes iris bombé and sudden trabecular closure.\n**Emergency Rx:** IV Mannitol 20% + Acetazolamide 500 mg → Topical Pilocarpine 2% once IOP < 40 mmHg → Definitive bilateral Nd:YAG Laser Peripheral Iridotomy.",
            fiveMarkAnswer = "1. **Predisposing Factors:** Small hypermetropic eye, shallow AC, thick anterior lens, older females.\n2. **Mechanism:** Mid-dilation → pupillary block → iris bombé → angle closure → rapid IOP surge (40–70 mmHg).\n3. **Clinical Features:** Severe pain, vomiting, coloured haloes, circumcorneal congestion, steamy cornea, shallow AC, mid-dilated vertically oval non-reacting pupil, stony hard globe.\n4. **Management:** IV Mannitol + Acetazolamide → topical Timolol + steroids → Pilocarpine 2% after IOP falls → Bilateral Nd:YAG Laser PI.",
            tenMarkAnswer = "1. **Definition & Risk Factors:** Anatomical (short axial length, shallow AC, narrow angle) and physiological triggers (dim light, mydriatics, emotional stress).\n2. **Etiopathogenesis:** Pupillary block → posterior chamber pressure rise → iris bombé → iridocorneal angle apposition → trabecular block.\n3. **Clinical Stages (5):** Latent, Subacute/prodromal, Acute congestive, Chronic angle-closure, Absolute glaucoma.\n4. **Signs & Vogt's Triad:** Steamy cornea, stony hard globe, vertically oval mid-dilated pupil, flare/cells, Glaukomflecken + iris atrophy + endothelial pigment.\n5. **Differential Diagnosis:** Acute anterior uveitis, acute conjunctivitis, lens-induced glaucoma.\n6. **Step-wise Management:** Immediate systemic hyperosmotics (IV Mannitol 20%) + CAI (Acetazolamide 500 mg) → topical beta-blocker + steroid → Pilocarpine 2% ONLY when IOP < 40 mmHg → Definitive Nd:YAG LPI in affected AND fellow eye (trabeculectomy if >180° PAS).",
            examinerTip = "Always explicitly state 'Pilocarpine is started ONLY after IOP starts falling (<40 mmHg) due to sphincter ischaemia' and 'prophylactic LPI in fellow eye'."
        ),
        flashcards = listOf(
            VisualFlashcard("gl1", "What constitutes Vogt's Triad of past acute PACG?", "Glaukomflecken, patchy iris atrophy, and pigment dispersion on corneal endothelium.", "Exam Classic"),
            VisualFlashcard("gl2", "Why is Pilocarpine withheld initially when IOP is 65 mmHg?", "High IOP causes pupillary sphincter ischaemia, making it unresponsive until systemic agents reduce IOP below ~40 mmHg.", "Pharmacology")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("gl_r1", "Why must the unaffected fellow eye also receive Nd:YAG Laser PI?", "Because anatomical predisposition (shallow AC / narrow angle) is bilateral, giving the fellow eye a ~50% risk of an acute attack within 5 years.", "Think anatomy")
        ),
        textbookReference = "A.K. Khurana — Comprehensive Ophthalmology, Chapter: Glaucoma",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 5. PSM — Levels of Prevention & Modes of Intervention
    // -------------------------------------------------------------------------
    private fun psmLevelsOfPreventionPackage() = VisualStudioTopicPackage(
        packageId = "vls_psm_levels_prevention",
        subjectId = "subj_psm",
        subjectName = "Community Medicine / PSM",
        chapterId = "vls_ch_psm_concepts",
        chapterTitle = "Concept of Health & Disease",
        topicId = "vls_top_psm_prevention",
        topicTitle = "Levels of Prevention & Five Modes of Intervention",
        linkedQuestionText = "Describe the four Levels of Prevention and five Modes of Intervention in relation to the Natural History of Disease with suitable Indian examples.",
        easyExplanationSummary = "Preventive medicine intervenes at four distinct points along the Natural History of Disease: BEFORE risk factors appear (Primordial), BEFORE disease starts (Primary), EARLY during disease (Secondary), and AFTER disability develops (Tertiary). Each level maps to specific Modes of Intervention defined in Park's PSM.",
        keyConcepts = listOf(
            "4 Levels of Prevention: Primordial, Primary, Secondary, Tertiary.",
            "5 Modes of Intervention: (1) Health Promotion, (2) Specific Protection [both Primary], (3) Early Diagnosis & Prompt Treatment [Secondary], (4) Disability Limitation, (5) Rehabilitation [both Tertiary].",
            "Primordial prevention prevents the EMERGENCE of risk factors themselves (e.g., discouraging smoking/junk food in school children).",
            "Disease → Impairment → Disability → Handicap sequence explains Tertiary prevention."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Primordial Prevention", "Preventing the development of risk factors in populations/children where they have not yet appeared (e.g., healthy school lifestyle policies)."),
            VisualTermExplanation("Specific Protection", "Targeted primary intervention against a specific disease — immunization, iodized salt, chemoprophylaxis, helmets, seatbelts."),
            VisualTermExplanation("Impairment vs Disability vs Handicap", "Impairment = anatomical/physiological loss (missing leg); Disability = inability to perform activity (cannot walk); Handicap = social disadvantage (loss of employment).")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_psm_prevention",
                title = "Natural History of Disease → 4 Levels & 5 Modes of Intervention",
                caption = "Original Park-aligned timeline mapping Pre-pathogenesis and Pathogenesis phases to prevention levels.",
                diagramType = "CLASSIFICATION",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 310">
                      <rect width="640" height="310" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="26" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Levels of Prevention &amp; Modes of Intervention</text>

                      <!-- Phase Header Bars -->
                      <rect x="20" y="42" width="290" height="28" rx="8" fill="#E2F2EE" stroke="#1D6A5B"/>
                      <text x="165" y="61" text-anchor="middle" font-size="11.5" font-weight="700" fill="#1D6A5B">PRE-PATHOGENESIS PHASE</text>
                      <rect x="330" y="42" width="290" height="28" rx="8" fill="#FAEAEA" stroke="#9F2B2B"/>
                      <text x="475" y="61" text-anchor="middle" font-size="11.5" font-weight="700" fill="#9F2B2B">PATHOGENESIS PHASE</text>

                      <!-- 4 Level Boxes -->
                      <g transform="translate(20,84)">
                        <rect width="138" height="198" rx="10" fill="#FFFFFF" stroke="#1D6A5B" stroke-width="1.6"/>
                        <rect width="138" height="32" rx="10" fill="#1D6A5B"/>
                        <text x="69" y="21" text-anchor="middle" font-size="11.5" font-weight="700" fill="#FFF">1. Primordial</text>
                        <text x="69" y="54" text-anchor="middle" font-size="10.5" font-weight="700" fill="#171A21">Target: No risk</text>
                        <text x="69" y="69" text-anchor="middle" font-size="10" fill="#565E6D">factors yet</text>
                        <line x1="14" y1="84" x2="124" y2="84" stroke="#E6E3DB"/>
                        <text x="69" y="104" text-anchor="middle" font-size="10" font-weight="700" fill="#1D6A5B">Mass &amp; Individual</text>
                        <text x="69" y="119" text-anchor="middle" font-size="10" font-weight="700" fill="#1D6A5B">Education</text>
                        <text x="69" y="148" text-anchor="middle" font-size="9.5" fill="#565E6D">Ex: Preventing</text>
                        <text x="69" y="162" text-anchor="middle" font-size="9.5" fill="#565E6D">smoking / obesity</text>
                        <text x="69" y="176" text-anchor="middle" font-size="9.5" fill="#565E6D">in children</text>
                      </g>

                      <g transform="translate(172,84)">
                        <rect width="138" height="198" rx="10" fill="#FFFFFF" stroke="#1B365D" stroke-width="1.6"/>
                        <rect width="138" height="32" rx="10" fill="#1B365D"/>
                        <text x="69" y="21" text-anchor="middle" font-size="11.5" font-weight="700" fill="#FFF">2. Primary</text>
                        <text x="69" y="54" text-anchor="middle" font-size="10.5" font-weight="700" fill="#171A21">Risk factors exist</text>
                        <text x="69" y="69" text-anchor="middle" font-size="10" fill="#565E6D">before disease</text>
                        <line x1="14" y1="84" x2="124" y2="84" stroke="#E6E3DB"/>
                        <text x="69" y="104" text-anchor="middle" font-size="10" font-weight="700" fill="#1B365D">1. Health Promotion</text>
                        <text x="69" y="122" text-anchor="middle" font-size="10" font-weight="700" fill="#1B365D">2. Specific Protection</text>
                        <text x="69" y="148" text-anchor="middle" font-size="9.5" fill="#565E6D">Ex: Vaccines, ORS,</text>
                        <text x="69" y="162" text-anchor="middle" font-size="9.5" fill="#565E6D">Iodized salt,</text>
                        <text x="69" y="176" text-anchor="middle" font-size="9.5" fill="#565E6D">Helmets, Safe water</text>
                      </g>

                      <g transform="translate(330,84)">
                        <rect width="138" height="198" rx="10" fill="#FFFFFF" stroke="#9A6623" stroke-width="1.6"/>
                        <rect width="138" height="32" rx="10" fill="#9A6623"/>
                        <text x="69" y="21" text-anchor="middle" font-size="11.5" font-weight="700" fill="#FFF">3. Secondary</text>
                        <text x="69" y="54" text-anchor="middle" font-size="10.5" font-weight="700" fill="#171A21">Early Pathogenesis</text>
                        <text x="69" y="69" text-anchor="middle" font-size="10" fill="#565E6D">halt progression</text>
                        <line x1="14" y1="84" x2="124" y2="84" stroke="#E6E3DB"/>
                        <text x="69" y="104" text-anchor="middle" font-size="10" font-weight="700" fill="#9A6623">3. Early Diagnosis</text>
                        <text x="69" y="120" text-anchor="middle" font-size="10" font-weight="700" fill="#9A6623">&amp; Prompt Rx</text>
                        <text x="69" y="148" text-anchor="middle" font-size="9.5" fill="#565E6D">Ex: Pap smear,</text>
                        <text x="69" y="162" text-anchor="middle" font-size="9.5" fill="#565E6D">Sputum CBNAAT +</text>
                        <text x="69" y="176" text-anchor="middle" font-size="9.5" fill="#565E6D">DOTS / MDT</text>
                      </g>

                      <g transform="translate(482,84)">
                        <rect width="138" height="198" rx="10" fill="#FFFFFF" stroke="#9F2B2B" stroke-width="1.6"/>
                        <rect width="138" height="32" rx="10" fill="#9F2B2B"/>
                        <text x="69" y="21" text-anchor="middle" font-size="11.5" font-weight="700" fill="#FFF">4. Tertiary</text>
                        <text x="69" y="54" text-anchor="middle" font-size="10.5" font-weight="700" fill="#171A21">Late Pathogenesis</text>
                        <text x="69" y="69" text-anchor="middle" font-size="10" fill="#565E6D">limit handicap</text>
                        <line x1="14" y1="84" x2="124" y2="84" stroke="#E6E3DB"/>
                        <text x="69" y="104" text-anchor="middle" font-size="10" font-weight="700" fill="#9F2B2B">4. Disability Limit.</text>
                        <text x="69" y="122" text-anchor="middle" font-size="10" font-weight="700" fill="#9F2B2B">5. Rehabilitation</text>
                        <text x="69" y="148" text-anchor="middle" font-size="9.5" fill="#565E6D">Ex: Jaipur foot,</text>
                        <text x="69" y="162" text-anchor="middle" font-size="9.5" fill="#565E6D">Physiotherapy,</text>
                        <text x="69" y="176" text-anchor="middle" font-size="9.5" fill="#565E6D">Vocational training</text>
                      </g>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("1", "Primordial", "Pre-pathogenesis before risk factors emerge."),
                    VisualDiagramLabel("2", "Primary", "Health Promotion + Specific Protection before disease onset."),
                    VisualDiagramLabel("3", "Secondary", "Early Diagnosis (screening) & Prompt Treatment to arrest disease & break transmission."),
                    VisualDiagramLabel("4", "Tertiary", "Disability Limitation + Rehabilitation (Medical, Vocational, Social, Psychological).")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_psm_disability_chain",
                title = "WHO Sequence: Disease → Impairment → Disability → Handicap",
                subtitle = "Exact example of Accident / Polio / Leprosy for Tertiary Prevention",
                steps = listOf(
                    VisualFlowStep("d1", "Disease / Event", "Road traffic accident or Poliomyelitis affecting lower limb.", "Event"),
                    VisualFlowStep("d2", "Impairment (Organ Level)", "Loss or abnormality of anatomical/physiological structure (e.g., loss of foot).", "Organ"),
                    VisualFlowStep("d3", "Disability (Person Level)", "Restriction in ability to perform normal human activity (inability to walk).", "Activity"),
                    VisualFlowStep("d4", "Handicap (Social Level)", "Social disadvantage preventing fulfillment of normal role (unemployment).", "Social")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_psm_five_modes",
                title = "Five Modes of Intervention & High-Yield Indian Examples",
                headers = listOf("Mode of Intervention", "Level", "Exam Examples"),
                rows = listOf(
                    listOf("1. Health Promotion", "Primary", "Health education, safe water, sanitation, balanced diet, lifestyle modification"),
                    listOf("2. Specific Protection", "Primary", "UIP Immunization, Vitamin A prophylaxis, Iodized salt, Chemoprophylaxis, Seatbelts"),
                    listOf("3. Early Diagnosis & Treatment", "Secondary", "Screening (Pap smear, mammography, BP check), NTEP CBNAAT + DOTS, Leprosy MDT"),
                    listOf("4. Disability Limitation", "Tertiary", "Rest in acute polio, splinting in leprosy, strict glycaemic control in diabetic foot"),
                    listOf("5. Rehabilitation", "Tertiary", "Jaipur foot (medical), vocational retraining, Braille school, social/psychological support")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("4 Types of Rehabilitation", "M-V-S-P", "Medical (restore function), Vocational (earning capacity), Social (family/community ties), Psychological (dignity & confidence).")
            ),
            memoryHooks = listOf(
                "Note classic NEET-PG trap: School eye screening / Pap smear = SECONDARY prevention (not Primary!).",
                "ORS in diarrhoea prevents dehydration complication → Disability Limitation (Tertiary) or Secondary prompt treatment depending on stage; Safe water = Primary!"
            ),
            examKeywords = listOf("Primordial", "Health Promotion", "Specific Protection", "Early Diagnosis", "Disability Limitation", "Rehabilitation", "Impairment-Disability-Handicap")
        ),
        clinicalSummary = "Every Indian National Health Programme (NTEP, NP-NCD, UIP, NPCB) is designed around these four levels so community physicians shift burden from costly tertiary care toward cost-effective primary and secondary prevention.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Applying All 4 Levels to Coronary Artery Disease (CAD)",
                vignette = "In a PHC catchment area, hypertension and myocardial infarction rates are rising.",
                bedsideClue = "Primordial: school tobacco-free/healthy diet curriculum; Primary: salt reduction & exercise in adults; Secondary: opportunistic BP/lipid screening + statins; Tertiary: cardiac rehab post-MI.",
                clinicalAction = "Integrate NP-NCD opportunistic screening (>30 yrs) at Health & Wellness Centres."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Describe Levels of Prevention and Modes of Intervention with examples.",
            twoMarkAnswer = "**4 Levels:** Primordial, Primary, Secondary, Tertiary.\n**5 Modes:** Health promotion, Specific protection, Early diagnosis & prompt treatment, Disability limitation, Rehabilitation.",
            fiveMarkAnswer = "1. **Primordial Prevention:** Prevents emergence of risk factors (school anti-smoking education).\n2. **Primary Prevention (Pre-pathogenesis):** Health promotion (sanitation, nutrition) & Specific protection (vaccines, iodized salt, helmets).\n3. **Secondary Prevention (Early pathogenesis):** Early diagnosis via screening & prompt treatment (NTEP DOTS, Pap smear).\n4. **Tertiary Prevention (Late pathogenesis):** Disability limitation & Rehabilitation (Medical, Vocational, Social, Psychological — e.g., Jaipur foot).",
            tenMarkAnswer = "1. **Concept & Link to Natural History of Disease:** Pre-pathogenesis (Primordial + Primary) vs Pathogenesis (Secondary + Tertiary).\n2. **Primordial Prevention:** Target (children/populations free of risk factors), methods (mass & individual education), examples (childhood obesity/smoking prevention).\n3. **Primary Prevention:** Population strategy vs High-risk strategy; Mode 1 (Health Promotion) & Mode 2 (Specific Protection with UIP vaccines, chemoprophylaxis, occupational PPE).\n4. **Secondary Prevention:** Mode 3 (Early Diagnosis & Prompt Treatment — screening tests, case finding, breaking chain of transmission in TB/leprosy).\n5. **Tertiary Prevention:** WHO Disease → Impairment → Disability → Handicap sequence; Mode 4 (Disability Limitation) & Mode 5 (Rehabilitation — Medical, Vocational, Social, Psychological).\n6. **Applied Example (Diabetes/CAD or TB):** Demonstrate all 4 levels in a single clean table.",
            examinerTip = "Always include the Disease → Impairment → Disability → Handicap chain and all 4 types of Rehabilitation (MVSP) in 10-mark answers."
        ),
        flashcards = listOf(
            VisualFlashcard("psm_p1", "Which level of prevention is Pap smear screening for cervical cancer?", "Secondary Prevention (Early Diagnosis & Prompt Treatment).", "Classic Trap"),
            VisualFlashcard("psm_p2", "Give an example distinguishing Impairment, Disability, and Handicap.", "Accident → Loss of leg (Impairment) → Unable to walk (Disability) → Unemployed (Handicap).", "WHO Definitions")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("psm_pr1", "How does Primordial prevention differ from Primary prevention?", "Primordial prevents the emergence of risk factors themselves (e.g., discouraging smoking uptake in children); Primary acts when risk factors are already present before disease starts.", "Think risk factor presence")
        ),
        textbookReference = "K. Park — Park's Textbook of Preventive and Social Medicine (27th Ed.), Ch. 2: Concept of Health & Disease",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 6. PSM — Cold Chain & ILR Vaccine Arrangement
    // -------------------------------------------------------------------------
    private fun psmColdChainIlrPackage() = VisualStudioTopicPackage(
        packageId = "vls_psm_cold_chain",
        subjectId = "subj_psm",
        subjectName = "Community Medicine / PSM",
        chapterId = "vls_ch_psm_immunization",
        chapterTitle = "Immunization & Cold Chain",
        topicId = "vls_top_psm_ilr",
        topicTitle = "Cold Chain System & ILR Vaccine Arrangement (UIP India)",
        linkedQuestionText = "Define Cold Chain. Draw a labelled diagram of vaccine arrangement inside an Ice-Lined Refrigerator (ILR) at PHC level and explain Shake Test & VVM.",
        easyExplanationSummary = "Cold chain is the uninterrupted system of storing and transporting vaccines at recommended low temperatures (+2°C to +8°C at PHC/session level) from manufacturer to beneficiary so vaccine potency is preserved. Inside a PHC Ice-Lined Refrigerator (ILR), the bottom is coldest—so heat-sensitive vaccines go at the bottom and freeze-sensitive T-series vaccines go in the top basket!",
        keyConcepts = listOf(
            "ILR maintains +2°C to +8°C with only 8 hours of electricity per 24 hours; monitored twice daily with a dial thermometer.",
            "Bottom (Coldest) of ILR: OPV, BCG, Measles/MR, JE, Rotavirus (heat-sensitive — tolerate freezing).",
            "Top Basket (Warmest, +4°C to +8°C) of ILR: Pentavalent, DPT, Td, Hepatitis B, IPV, PCV (freeze-sensitive 'T-series' — NEVER freeze!).",
            "Vaccine Vial Monitor (VVM): Stages 1 & 2 = USABLE; Stages 3 & 4 (inner square same color or darker than outer circle) = DISCARD.",
            "Shake Test detects freezing damage in freeze-sensitive (adsorbed) vaccines (Hep B, DPT, Pentavalent, Td)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Ice-Lined Refrigerator (ILR)", "Top-opening refrigerator lined with ice tubes/packs that holds vaccines safely at +2°C to +8°C even during prolonged power cuts at PHCs."),
            VisualTermExplanation("Open Vial Policy (OVP)", "Allows reuse of opened multi-dose vials (OPV, DPT, Hep B, Pentavalent, Td, IPV) up to 28 days if stored properly with intact VVM — does NOT apply to BCG, Measles/MR, JE (reconstituted → discard after 4 hours).")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_psm_ilr",
                title = "Ice-Lined Refrigerator (ILR) — Top-to-Bottom Vaccine Arrangement",
                caption = "Original UIP India PHC cold-chain schematic showing freeze-sensitive top basket vs heat-sensitive bottom.",
                diagramType = "ANATOMY_SCHEMATIC",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 340">
                      <rect width="640" height="340" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="26" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">ILR Vaccine Arrangement (+2°C to +8°C) at PHC</text>

                      <!-- ILR Outer Tank -->
                      <rect x="44" y="44" width="330" height="272" rx="12" fill="#E7EEF7" stroke="#1B365D" stroke-width="2.4"/>
                      <rect x="60" y="56" width="298" height="248" rx="8" fill="#FFFFFF" stroke="#8C96A6" stroke-width="1.2"/>

                      <!-- Top Basket: Freeze Sensitive -->
                      <rect x="74" y="70" width="270" height="72" rx="8" fill="#FAEAEA" stroke="#9F2B2B" stroke-width="1.8"/>
                      <text x="209" y="92" text-anchor="middle" font-size="12" font-weight="700" fill="#9F2B2B">TOP BASKET (Warmest: +4°C to +8°C)</text>
                      <text x="209" y="110" text-anchor="middle" font-size="11" font-weight="700" fill="#171A21">FREEZE-SENSITIVE (T-Series)</text>
                      <text x="209" y="128" text-anchor="middle" font-size="10.5" fill="#464E5D">Hep B • DPT • Pentavalent • Td • IPV • PCV</text>

                      <!-- Middle Zone: Diluents -->
                      <rect x="74" y="152" width="270" height="48" rx="8" fill="#FAF0DC" stroke="#9A6623" stroke-width="1.5"/>
                      <text x="209" y="173" text-anchor="middle" font-size="11.5" font-weight="700" fill="#9A6623">MIDDLE: Matched Diluents &amp; Thermometer</text>
                      <text x="209" y="190" text-anchor="middle" font-size="10" fill="#565E6D">Keep BCG/MR diluents +2°C to +8°C 24h before use</text>

                      <!-- Bottom Basket: Heat Sensitive -->
                      <rect x="74" y="210" width="270" height="78" rx="8" fill="#E2F2EE" stroke="#1D6A5B" stroke-width="1.8"/>
                      <text x="209" y="232" text-anchor="middle" font-size="12" font-weight="700" fill="#1D6A5B">BOTTOM (Coldest: +2°C to +4°C)</text>
                      <text x="209" y="250" text-anchor="middle" font-size="11" font-weight="700" fill="#171A21">HEAT-SENSITIVE VACCINES</text>
                      <text x="209" y="268" text-anchor="middle" font-size="10.5" fill="#464E5D">OPV • BCG • Measles/MR • JE • Rotavirus</text>

                      <!-- Right Side VVM Legend -->
                      <rect x="396" y="44" width="222" height="272" rx="12" fill="#FFFFFF" stroke="#D4D0C7" stroke-width="1.2"/>
                      <text x="507" y="68" text-anchor="middle" font-size="12.5" font-weight="700" fill="#1B365D">VVM — 4 Stages</text>

                      <circle cx="430" cy="108" r="14" fill="#5E4B8B"/><rect x="423" y="101" width="14" height="14" fill="#FFFFFF"/>
                      <text x="454" y="106" font-size="11" font-weight="700" fill="#1D6A5B">Stage 1: USE</text>
                      <text x="454" y="120" font-size="9.5" fill="#565E6D">Inner square white</text>

                      <circle cx="430" cy="158" r="14" fill="#5E4B8B"/><rect x="423" y="151" width="14" height="14" fill="#C9BEE3"/>
                      <text x="454" y="156" font-size="11" font-weight="700" fill="#1D6A5B">Stage 2: USE FIRST</text>
                      <text x="454" y="170" font-size="9.5" fill="#565E6D">Lighter than outer ring</text>

                      <circle cx="430" cy="208" r="14" fill="#5E4B8B"/><rect x="423" y="201" width="14" height="14" fill="#5E4B8B" stroke="#FFF" stroke-width="0.6"/>
                      <text x="454" y="206" font-size="11" font-weight="700" fill="#9F2B2B">Stage 3: DISCARD</text>
                      <text x="454" y="220" font-size="9.5" fill="#565E6D">Same color as outer ring</text>

                      <circle cx="430" cy="258" r="14" fill="#5E4B8B"/><rect x="423" y="251" width="14" height="14" fill="#2A1D47"/>
                      <text x="454" y="256" font-size="11" font-weight="700" fill="#9F2B2B">Stage 4: DISCARD</text>
                      <text x="454" y="270" font-size="9.5" fill="#565E6D">Darker than outer ring</text>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("Top", "Freeze-Sensitive Vaccines", "Hep B (most freeze-sensitive), DPT, Pentavalent, Td, IPV, PCV."),
                    VisualDiagramLabel("Mid", "Diluents & Dial Thermometer", "Never keep food/water inside ILR; check temperature twice daily."),
                    VisualDiagramLabel("Bot", "Heat-Sensitive Vaccines", "OPV (most heat-sensitive), BCG, Measles/MR, JE, Rotavirus."),
                    VisualDiagramLabel("VVM", "Vaccine Vial Monitor", "Heat-sensitive label; discard once inner square matches or is darker than outer circle.")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_psm_cold_chain_levels",
                title = "Cold Chain Flow from State Store to Session Site",
                subtitle = "Equipment used at each tier in UIP India",
                steps = listOf(
                    VisualFlowStep("cc1", "State / Regional Vaccine Store", "Walk-in Coolers (WIC, +2 to +8°C) & Walk-in Freezers (WIF, −15 to −25°C) — stores 3 months stock.", "State"),
                    VisualFlowStep("cc2", "District Vaccine Store", "Large ILRs (+2 to +8°C) & Large Deep Freezers (making ice packs) — stores 1 month stock.", "District"),
                    VisualFlowStep("cc3", "Primary Health Centre (PHC)", "Small ILR (+2 to +8°C for vaccines) & Small Deep Freezer (ONLY for freezing ice packs, NOT vaccines!).", "PHC"),
                    VisualFlowStep("cc4", "Sub-Centre / Outreach Session", "Vaccine Carrier (16–20 vials, 4 conditioned ice packs, holds 48 hrs) & Day Carrier (6–8 vials).", "Session")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_cold_chain_sens",
                title = "Heat Sensitivity vs Freeze Sensitivity of UIP Vaccines",
                headers = listOf("Category", "Most Sensitive (Rank #1)", "Other Vaccines in Group", "ILR Placement"),
                rows = listOf(
                    listOf("Heat-Sensitive", "OPV (most heat-sensitive)", "Measles/MR, BCG (reconstituted), JE, Rotavirus", "Bottom of ILR (coldest)"),
                    listOf("Freeze-Sensitive", "Hepatitis B (most freeze-sensitive)", "Pentavalent, DPT, Td, IPV, PCV", "Top basket of ILR (warmest)")
                ),
                takeawayNote = "At PHC level, Deep Freezer is NEVER used to store vaccines — only to freeze ice packs!"
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("Top of ILR (Freeze-Sensitive)", "T-Series + HepB + IPV + PCV", "Td, DPT, Pentavalent, Hep B, IPV, PCV stay on TOP away from freezing floor."),
                VisualMnemonic("Reconstituted 4-Hour Rule", "B - M - J (4 Hours)", "BCG, Measles/MR, JE must be discarded 4 hours after reconstitution (NOT eligible for 28-day Open Vial Policy).")
            ),
            memoryHooks = listOf(
                "Most heat-sensitive vaccine = OPV; Most freeze-sensitive = Hepatitis B.",
                "Conditioned ice packs sweat (water droplets visible, ice rattles inside) before placing in vaccine carrier to prevent freezing T-series vials."
            ),
            examKeywords = listOf("+2°C to +8°C", "ILR", "Deep Freezer", "Vaccine Carrier", "VVM Stages 1–4", "Shake Test", "Open Vial Policy 28 Days")
        ),
        clinicalSummary = "A single break in the cold chain (freezing Pentavalent or overheating OPV) renders vaccination ineffective—leading to preventable outbreaks of polio, measles, or diphtheria even with high reported coverage.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Suspected Frozen Pentavalent Vial at Outreach Camp",
                vignette = "An ANM notices ice crystals on a Pentavalent vial packed directly against unconditioned ice packs.",
                bedsideClue = "Perform the Shake Test against a deliberately frozen control vial: if the test vial settles at the same rapid rate with granular sediment as the control, it was frozen.",
                clinicalAction = "Discard the frozen batch immediately and train staff on conditioning ice packs before loading vaccine carriers."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Define Cold Chain. Explain ILR vaccine arrangement, VVM, and Shake Test.",
            twoMarkAnswer = "**Cold Chain:** System of storing and transporting vaccines at recommended low temperatures (+2°C to +8°C at PHC) from manufacturer to beneficiary.\n**ILR Rule:** Heat-sensitive (OPV, BCG, MR) at Bottom; Freeze-sensitive (Hep B, DPT, Pentavalent, Td, IPV) in Top basket.",
            fiveMarkAnswer = "1. **Definition:** Uninterrupted low-temperature storage & transport (+2°C to +8°C) preserving vaccine potency.\n2. **Equipment by Tier:** WIC/WIF (State) → Large ILR/DF (District) → Small ILR/DF (PHC) → Vaccine Carrier (Session).\n3. **ILR Arrangement:** Bottom = OPV, BCG, MR, JE, Rota; Top basket = Hep B, Pentavalent, DPT, Td, IPV, PCV.\n4. **Monitoring:** Dial thermometer (twice daily), VVM (Stages 1–2 usable; 3–4 discard), and Shake Test for freeze-sensitive vaccines.",
            tenMarkAnswer = "1. **Definition & Importance:** Maintaining potency (+2°C to +8°C) from factory to child; greatest risk of failure is at Sub-centre/session level.\n2. **Cold Chain Equipment Hierarchy:** State (WIC/WIF — 3 mo), District (Large ILR/DF — 1 mo), PHC (Small ILR + DF for ice packs only), Outreach (Vaccine carrier with 4 conditioned ice packs for 48 hrs).\n3. **ILR Design & Vaccine Placement (Draw Diagram):** Explain ice lining (8 hrs power/day), bottom heat-sensitive vs top freeze-sensitive basket, diluents, and do's/don'ts.\n4. **Vaccine Vial Monitor (VVM):** Cumulative heat indicator (Stages 1–4); discard at Stage 3/4.\n5. **Shake Test:** Step-wise comparison against frozen control vial for adsorbed freeze-sensitive vaccines (Hep B, DPT, Pentavalent, Td).\n6. **Open Vial Policy (28 Days) & Conditioned Ice Packs:** Eligible liquid vaccines vs 4-hour discard rule for reconstituted BCG/MR/JE.",
            examinerTip = "Draw the ILR box with Top (Freeze-sensitive) and Bottom (Heat-sensitive) clearly labelled — it is a guaranteed 10/10 visual anchor in PSM!"
        ),
        flashcards = listOf(
            VisualFlashcard("cc_f1", "At a PHC, what is stored inside the Deep Freezer?", "ONLY ice packs (NEVER vaccines at PHC level — vaccines go in the ILR!).", "High Yield"),
            VisualFlashcard("cc_f2", "When must a vial be discarded based on its VVM?", "At Stage 3 (inner square same color as outer circle) or Stage 4 (inner square darker than outer circle).", "VVM")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("cc_r1", "Which three UIP vaccines are excluded from the 28-day Open Vial Policy?", "BCG, Measles/MR, and Japanese Encephalitis (JE) — all reconstituted vaccines must be discarded within 4 hours of reconstitution.", "Reconstituted live vaccines")
        ),
        textbookReference = "K. Park — Park's Textbook of Preventive and Social Medicine (27th Ed.), Immunization & Cold Chain",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 7. FMT — Postmortem Changes (Algor, Livor & Rigor Mortis)
    // -------------------------------------------------------------------------
    private fun fmtPostmortemChangesPackage() = VisualStudioTopicPackage(
        packageId = "vls_fmt_postmortem_changes",
        subjectId = "subj_fmt_y3",
        subjectName = "Forensic Medicine & Toxicology",
        chapterId = "vls_ch_fmt_thanatology",
        chapterTitle = "Forensic Thanatology",
        topicId = "vls_top_fmt_rigor",
        topicTitle = "Postmortem Changes — Algor, Livor & Rigor Mortis Timeline",
        linkedQuestionText = "Describe the mechanism, sequence, and medicolegal importance of Rigor Mortis. Differentiate Rigor Mortis from Cadaveric Spasm.",
        easyExplanationSummary = "After somatic death, predictable early postmortem changes help forensic doctors estimate Time Since Death (TSD) and detect whether a body was moved: body cooling (Algor mortis), gravitational pooling of blood (Livor mortis / postmortem staining), and ATP-depletion stiffening of muscles (Rigor mortis — following the classic 12–12–12 rule in temperate climate, faster in Indian summer!).",
        keyConcepts = listOf(
            "Rigor Mortis mechanism: Depletion of muscle ATP below ~15% prevents actin–myosin detachment → rigid actomyosin complex.",
            "Nysten's Rule (order of appearance): Involuntary muscles (heart first ~1 hr) → eyelids (3–4 hrs) → face/jaw → neck → upper limbs → trunk → lower limbs → small muscles of fingers/toes last; disappears in the SAME order.",
            "Indian climate timing: Onset 1–2 hrs, complete by 9–12 hrs, stays 12 hrs, passes off by 18–36 hrs (temperate 12–12–12 rule).",
            "Livor Mortis (Hypostasis): Appears 1–3 hrs, becomes FIXED by 6–8 hrs (helps detect postmortem body shifting) and color indicates poison (cherry-red = CO/Cyanide; chocolate-brown = nitrites/metHb)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Primary Flaccidity", "Immediate postmortem muscle relaxation lasting 1–3 hours before rigor mortis sets in; muscles still respond to electrical stimuli."),
            VisualTermExplanation("Cadaveric Spasm (Instantaneous Rigor)", "Rare instantaneous stiffening of a localized voluntary muscle group at the exact moment of violent/emotional death — NO primary flaccidity, cannot be simulated postmortem."),
            VisualTermExplanation("Secondary Flaccidity", "Relaxation of rigor mortis caused by autolysis/putrefaction breaking down muscle proteins.")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_fmt_pm_timeline",
                title = "Early Postmortem Changes — Time Since Death (TSD) Timeline",
                caption = "Original forensic schematic plotting Livor Mortis, Rigor Mortis (Indian climate), and Putrefaction.",
                diagramType = "PATHWAY",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 310">
                      <rect width="640" height="310" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="26" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Postmortem Timeline (Indian Climate Reference)</text>

                      <!-- Time Axis -->
                      <line x1="60" y1="262" x2="600" y2="262" stroke="#1B365D" stroke-width="2"/>
                      <text x="60" y="282" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">0 hr</text>
                      <text x="150" y="282" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">3 hrs</text>
                      <text x="240" y="282" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">6–8 hrs</text>
                      <text x="350" y="282" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">12 hrs</text>
                      <text x="475" y="282" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">24 hrs</text>
                      <text x="590" y="282" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1B365D">36+ hrs</text>

                      <!-- Row 1: Livor Mortis -->
                      <text x="60" y="64" font-size="11.5" font-weight="700" fill="#5E4B8B">Livor Mortis (Postmortem Staining)</text>
                      <rect x="85" y="72" width="155" height="28" rx="6" fill="#EEEAF7" stroke="#5E4B8B"/>
                      <text x="162" y="90" text-anchor="middle" font-size="10" font-weight="600" fill="#3B2D5E">Appears &amp; Blanches (1–6h)</text>
                      <rect x="242" y="72" width="348" height="28" rx="6" fill="#5E4B8B"/>
                      <text x="416" y="90" text-anchor="middle" font-size="10.5" font-weight="700" fill="#FFFFFF">FIXED Hypostasis (6–8 hrs onwards — detects body shifting)</text>

                      <!-- Row 2: Rigor Mortis -->
                      <text x="60" y="130" font-size="11.5" font-weight="700" fill="#1B365D">Rigor Mortis (ATP Depletion — Nysten's Order)</text>
                      <rect x="60" y="138" width="52" height="30" rx="6" fill="#F4F2EC" stroke="#8C96A6"/>
                      <text x="86" y="157" text-anchor="middle" font-size="9" font-weight="600" fill="#565E6D">1° Flac.</text>
                      <rect x="114" y="138" width="234" height="30" rx="6" fill="#E7EEF7" stroke="#1B365D" stroke-width="1.4"/>
                      <text x="231" y="157" text-anchor="middle" font-size="10" font-weight="700" fill="#1B365D">Develops (Eyelids → Legs: 2–12h)</text>
                      <rect x="350" y="138" width="122" height="30" rx="6" fill="#1B365D"/>
                      <text x="411" y="157" text-anchor="middle" font-size="10" font-weight="700" fill="#FFF">Peak (12–24h)</text>
                      <rect x="474" y="138" width="116" height="30" rx="6" fill="#FAF0DC" stroke="#9A6623"/>
                      <text x="532" y="157" text-anchor="middle" font-size="10" font-weight="600" fill="#9A6623">Passes off (2° Flac.)</text>

                      <!-- Row 3: Putrefaction -->
                      <text x="60" y="200" font-size="11.5" font-weight="700" fill="#1D6A5B">Putrefaction (Greenish Discoloration — Right Iliac Fossa)</text>
                      <rect x="360" y="208" width="230" height="28" rx="6" fill="#E2F2EE" stroke="#1D6A5B" stroke-width="1.4"/>
                      <text x="475" y="226" text-anchor="middle" font-size="10" font-weight="700" fill="#1D6A5B">RIF Greenish Patch (12–18h summer / 18–36h)</text>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("1", "Livor Mortis Fixation", "Fixes at 6–8 hours; non-blanching on pressure. Color reveals poisons (CO = cherry red)."),
                    VisualDiagramLabel("2", "Rigor Mortis (Nysten's Order)", "Heart → Eyelids → Jaw → Neck → Limbs; disappears in exact same sequence."),
                    VisualDiagramLabel("3", "Putrefaction (RIF)", "First external sign: greenish discoloration over Right Iliac Fossa (caecum, sulfhaemoglobin).")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_fmt_rigor_biochem",
                title = "Biochemical Mechanism of Rigor Mortis",
                subtitle = "ATP-dependent actin–myosin locking & putrefactive release",
                steps = listOf(
                    VisualFlowStep("rm1", "Cessation of Circulation & Aerobic Metabolism", "No oxygen delivery → anaerobic glycolysis depletes muscle glycogen & produces lactic acid (pH drops).", "Trigger"),
                    VisualFlowStep("rm2", "ATP Drops Below 15% of Normal", "Calcium leaks from sarcoplasmic reticulum; actin & myosin bind tightly but cannot detach without ATP.", "Locking"),
                    VisualFlowStep("rm3", "Stiffening of Smooth & Skeletal Muscles", "Follows Nysten's order (eyelids → jaw → neck → upper limbs → trunk → lower limbs).", "Rigor"),
                    VisualFlowStep("rm4", "Secondary Flaccidity (Autolysis)", "Proteolytic enzymes & bacterial putrefaction break down actomyosin → rigor passes off in same order.", "Resolution")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_rigor_vs_spasm",
                title = "Rigor Mortis vs Cadaveric Spasm (Exam Classic Table)",
                headers = listOf("Feature", "Rigor Mortis", "Cadaveric Spasm"),
                rows = listOf(
                    listOf("Onset", "Delayed (1–2 hrs after primary flaccidity)", "Instantaneous at moment of death (NO primary flaccidity)"),
                    listOf("Muscles Involved", "All voluntary & involuntary muscles sequentially", "Usually localized voluntary group (e.g., hand gripping weapon/weeds)"),
                    listOf("Force to Break", "Moderate force overcomes stiffness", "Very great force required to break"),
                    listOf("Mechanism", "Postmortem ATP depletion", "Vital neurogenic / extreme pre-mortem stress"),
                    listOf("Medicolegal Value", "Estimates Time Since Death (TSD)", "Indicates last act of life (suicide weapon grip, drowning weeds) — cannot be faked")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("Conditions Simulating Rigor Mortis", "H - C - G - C", "Heat stiffening (>65°C pugilistic), Cold stiffening (<0°C), Gas stiffening (putrefaction), Cadaveric spasm."),
                VisualMnemonic("Livor Mortis Poison Colors", "CO-Cherry, Nitrite-Chocolate, H2S-Green", "CO/CN = Cherry red; Nitrites/Aniline = Chocolate brown; Phosphorus/H2S = Bluish-green.")
            ),
            memoryHooks = listOf(
                "First external sign of putrefaction = Greenish discoloration over Right Iliac Fossa (superficial caecum + H2S → sulfhaemoglobin).",
                "Prostate (males) and non-gravid Uterus (females) are the LAST internal organs to putrefy."
            ),
            examKeywords = listOf("ATP Depletion", "Nysten's Rule", "12–12–12 Rule", "Cadaveric Spasm", "Heat Stiffening", "Livor Fixation 6–8h", "Sulfhaemoglobin RIF")
        ),
        clinicalSummary = "Distinguishing true cadaveric spasm from staged rigor mortis and checking livor mortis fixation routinely determines whether a death was suicide, homicide, or a moved crime scene.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Body Found Supine with Fixed Livor on Anterior Chest",
                vignette = "During autopsy of a deceased male found lying on his back, fixed non-blanching bluish-purple staining is present on the anterior chest and face.",
                bedsideClue = "Livor mortis forms on dependent surfaces and fixes by 6–8 hours.",
                clinicalAction = "Conclude the deceased remained prone for at least 6–8 hours after death and was shifted to the supine position afterwards."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Describe Rigor Mortis and differentiate it from Cadaveric Spasm.",
            twoMarkAnswer = "**Rigor Mortis:** Postmortem stiffening of voluntary and involuntary muscles caused by ATP depletion (<15%), preventing actin–myosin detachment.\n**Order:** Follows Nysten's rule (heart → eyelids → jaw → neck → trunk → limbs); disappears in the same order.",
            fiveMarkAnswer = "1. **Mechanism:** Anaerobic glycolysis post-death depletes ATP → irreversible actomyosin cross-bridges → stiffness until autolysis.\n2. **Sequence & Timing:** Appears in heart (~1 hr), eyelids (3–4 hrs), face, neck, limbs; Indian climate onset 1–2 hrs, complete 9–12 hrs, passes off 18–36 hrs.\n3. **Factors Modifying Onset:** Faster in heat, exhaustion, strychnine, cholera; slower in cold, well-nourished, sudden asphyxia.\n4. **Rigor Mortis vs Cadaveric Spasm:** Delayed vs instantaneous; generalized vs localized; moderate vs extreme force; TSD estimation vs last vital act.",
            tenMarkAnswer = "1. **Definition & Biochemical Basis:** Loss of ATP below 15% prevents dissociation of actin–myosin filaments; passes off during secondary flaccidity due to proteolytic breakdown.\n2. **Order of Appearance & Disappearance (Nysten's Rule):** Involuntary muscles (myocardium, iris, dartos, arrector pili) → eyelids → jaw → neck → upper limbs → trunk → lower limbs → small digits; disappears in identical order.\n3. **Time Course (Indian vs Temperate Climate):** Indian summer/winter vs classic 12–12–12 rule.\n4. **Factors Modifying Rigor Mortis:** Age (extremes faster), muscular state (exhaustion/convulsions faster), temperature (warm accelerates, cold delays), cause of death (septicaemia, cholera, strychnine fast; arsenic/CO slow).\n5. **Conditions Simulating Rigor Mortis:** Heat stiffening (>65°C pugilistic attitude), Cold stiffening (<0°C), Gas stiffening, Cadaveric spasm.\n6. **Detailed Comparison Table:** Rigor Mortis vs Cadaveric Spasm + Medicolegal importance (TSD, position at death, distinguishing suicide vs staged homicide).",
            examinerTip = "Always mention both Indian climate timing AND the classic temperate 12–12–12 rule, plus a neat 5-row comparison table vs Cadaveric Spasm."
        ),
        flashcards = listOf(
            VisualFlashcard("fmt_f1", "What is the biochemical trigger of Rigor Mortis?", "Depletion of muscle ATP below ~15%, locking actin and myosin together.", "Biochemistry"),
            VisualFlashcard("fmt_f2", "At what temperature does Heat Stiffening with pugilistic attitude occur?", "Above 65°C due to coagulation of muscle proteins (flexors stronger than extensors).", "Simulation")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("fmt_r1", "Which internal organs are the LAST to undergo putrefaction?", "Non-gravid uterus in females and prostate gland in males (high fibrous content).", "Forensic Classic")
        ),
        textbookReference = "K.S. Narayan Reddy — The Essentials of Forensic Medicine & Toxicology, Chapter: Postmortem Changes",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )

    // -------------------------------------------------------------------------
    // 8. FMT — Organophosphorus (OP) Poisoning
    // -------------------------------------------------------------------------
    private fun fmtOrganophosphorusPoisoningPackage() = VisualStudioTopicPackage(
        packageId = "vls_fmt_op_poisoning",
        subjectId = "subj_fmt_y3",
        subjectName = "Forensic Medicine & Toxicology",
        chapterId = "vls_ch_fmt_toxicology",
        chapterTitle = "Agricultural Poisons",
        topicId = "vls_top_fmt_op",
        topicTitle = "Organophosphorus (OP) Poisoning — Cholinergic Crisis & Atropine–PAM Protocol",
        linkedQuestionText = "Describe the mechanism of action, clinical features (Muscarinic, Nicotinic & CNS), management, and postmortem findings of Organophosphorus Poisoning.",
        easyExplanationSummary = "Organophosphorus insecticides (malathion, parathion, chlorpyrifos, monocrotophos) irreversibly phosphorylate Acetylcholinesterase (AChE). Without AChE to break down acetylcholine, massive acetylcholine floods muscarinic, nicotinic, and CNS receptors—causing wet bronchorrhoea ('drowning in own secretions'), pinpoint pupils, fasciculations, and respiratory arrest.",
        keyConcepts = listOf(
            "Mechanism: Irreversible phosphorylation of Acetylcholinesterase (AChE) → acetylcholine excess; bond undergoes 'aging' (dealkylation) after which Oximes (PAM) cannot reactivate it.",
            "Muscarinic ('Wet' DUMBELS): Diarrhoea, Urination, Miosis (pinpoint), Bronchorrhoea/Bronchospasm/Bradycardia, Emesis, Lacrimation, Salivation.",
            "Nicotinic ('Muscle' Fasciculations): Muscle fasciculations, cramps, weakness, diaphragmatic paralysis, tachycardia/hypertension.",
            "Intermediate Syndrome (24–96 hrs): Proximal limb & neck flexor weakness + respiratory muscle paralysis (does NOT respond to atropine).",
            "Specific Antidotes: IV Atropine (blocks muscarinic receptors; endpoint = clear chest, dry axillae, HR > 80–100) + IV Pralidoxime / 2-PAM (reactivates AChE before aging)."
        ),
        difficultTerms = listOf(
            VisualTermExplanation("Enzyme Aging", "Time-dependent loss of an alkyl group from phosphorylated AChE, making the OP–enzyme bond permanent and resistant to Pralidoxime (PAM)."),
            VisualTermExplanation("Atropinization Endpoint", "Clear lungs (no crepitations/bronchorrhoea), dry axillae, heart rate > 80–100/min, systolic BP > 80 mmHg, and pupils no longer pinpoint.")
        ),
        diagrams = listOf(
            VisualDiagramAsset(
                id = "diag_fmt_op_synapse",
                title = "Organophosphorus Mechanism at Cholinergic Synapse & Antidote Sites",
                caption = "Original toxicology schematic illustrating AChE phosphorylation, ACh flood, and exact sites of Atropine vs Pralidoxime.",
                diagramType = "ANATOMY_SCHEMATIC",
                svgContent = """
                    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 330">
                      <rect width="640" height="330" rx="14" fill="#FAF9F6"/>
                      <text x="320" y="26" text-anchor="middle" font-size="15" font-weight="700" fill="#1B365D">Organophosphorus Mechanism &amp; Antidote Sites</text>

                      <!-- Presynaptic Terminal -->
                      <path d="M230,44 L410,44 L390,114 Q320,136 250,114 Z" fill="#E7EEF7" stroke="#1B365D" stroke-width="2"/>
                      <text x="320" y="72" text-anchor="middle" font-size="12" font-weight="700" fill="#1B365D">Presynaptic Neuron</text>
                      <circle cx="288" cy="100" r="9" fill="#1D6A5B"/><text x="288" y="103" text-anchor="middle" font-size="8" font-weight="700" fill="#FFF">ACh</text>
                      <circle cx="320" cy="104" r="9" fill="#1D6A5B"/><text x="320" y="107" text-anchor="middle" font-size="8" font-weight="700" fill="#FFF">ACh</text>
                      <circle cx="352" cy="100" r="9" fill="#1D6A5B"/><text x="352" y="103" text-anchor="middle" font-size="8" font-weight="700" fill="#FFF">ACh</text>

                      <!-- Synaptic Cleft: AChE blocked by OP -->
                      <rect x="44" y="140" width="194" height="72" rx="10" fill="#FAEAEA" stroke="#9F2B2B" stroke-width="1.6"/>
                      <text x="141" y="162" text-anchor="middle" font-size="11.5" font-weight="700" fill="#9F2B2B">OP Blocks AChE</text>
                      <text x="141" y="179" text-anchor="middle" font-size="10" fill="#464E5D">Phosphorylates enzyme →</text>
                      <text x="141" y="195" text-anchor="middle" font-size="10" font-weight="600" fill="#9F2B2B">Massive ACh Accumulation</text>

                      <!-- PAM Reactivates -->
                      <rect x="402" y="140" width="194" height="72" rx="10" fill="#E2F2EE" stroke="#1D6A5B" stroke-width="1.6"/>
                      <text x="499" y="162" text-anchor="middle" font-size="11.5" font-weight="700" fill="#1D6A5B">2-PAM (Pralidoxime)</text>
                      <text x="499" y="179" text-anchor="middle" font-size="10" fill="#464E5D">Regenerates AChE (give early</text>
                      <text x="499" y="195" text-anchor="middle" font-size="10" font-weight="600" fill="#1D6A5B">before 'Aging' — fixes Nicotinic)</text>

                      <!-- Arrows into cleft -->
                      <line x1="238" y1="176" x2="294" y2="176" stroke="#9F2B2B" stroke-width="2"/>
                      <line x1="402" y1="176" x2="346" y2="176" stroke="#1D6A5B" stroke-width="2"/>
                      <circle cx="320" cy="176" r="22" fill="#FAF0DC" stroke="#9A6623" stroke-width="2"/>
                      <text x="320" y="180" text-anchor="middle" font-size="11" font-weight="700" fill="#9A6623">AChE</text>

                      <!-- Postsynaptic Receptors -->
                      <rect x="64" y="242" width="236" height="68" rx="10" fill="#FFFFFF" stroke="#1B365D" stroke-width="1.8"/>
                      <text x="182" y="264" text-anchor="middle" font-size="11.5" font-weight="700" fill="#1B365D">Muscarinic Receptors (DUMBELS)</text>
                      <text x="182" y="281" text-anchor="middle" font-size="10" fill="#565E6D">Bronchorrhoea, Miosis, Bradycardia</text>
                      <text x="182" y="298" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1D6A5B">Antidote: IV ATROPINE (Life-saving)</text>

                      <rect x="340" y="242" width="236" height="68" rx="10" fill="#FFFFFF" stroke="#9A6623" stroke-width="1.8"/>
                      <text x="458" y="264" text-anchor="middle" font-size="11.5" font-weight="700" fill="#9A6623">Nicotinic Receptors (NMJ)</text>
                      <text x="458" y="281" text-anchor="middle" font-size="10" fill="#565E6D">Fasciculations, Respiratory Paralysis</text>
                      <text x="458" y="298" text-anchor="middle" font-size="10.5" font-weight="700" fill="#1D6A5B">Antidote: IV 2-PAM + Ventilation</text>
                    </svg>
                """.trimIndent(),
                labels = listOf(
                    VisualDiagramLabel("1", "AChE Phosphorylation", "OP binds esteratic site of AChE preventing ACh breakdown."),
                    VisualDiagramLabel("2", "IV Atropine", "Competitive muscarinic antagonist — dries bronchorrhoea; does NOT reverse nicotinic paralysis."),
                    VisualDiagramLabel("3", "IV Pralidoxime (2-PAM)", "Oxime reactivator — breaks OP–AChE bond before aging; reverses nicotinic fasciculations/weakness.")
                ),
                source = VisualDiagramSource.CURATED_VERIFIED,
                isVerified = true,
                flaggedForReview = false
            )
        ),
        flowcharts = listOf(
            VisualFlowchart(
                id = "fc_fmt_op_resus",
                title = "Emergency Resuscitation Protocol for OP Poisoning",
                subtitle = "Exact casualty sequence (Airway + Decontamination + Atropine Doubling + PAM)",
                steps = listOf(
                    VisualFlowStep("op1", "ABC, Oxygen & Decontamination", "Suction secretions, high-flow O2 (avoid atropine before oxygenation if severely hypoxic), remove clothes & wash skin with soap/water.", "Emergency"),
                    VisualFlowStep("op2", "IV Atropine Doubling Regimen", "Give 2–5 mg IV bolus; double dose every 5 min until atropinization (clear chest, dry axillae, HR > 80–100); then continuous infusion.", "First-Line"),
                    VisualFlowStep("op3", "IV Pralidoxime (2-PAM) Early", "1–2 g IV slow infusion over 30 min, then 500 mg/hr (before enzyme aging). Contraindicated in pure Carbamate poisoning.", "Reactivator"),
                    VisualFlowStep("op4", "Seizure Control & Watch for Intermediate Syndrome", "IV Diazepam for seizures/agitation; monitor neck-flexion power & ventilation for 4 days.", "ICU Care")
                )
            )
        ),
        classificationTables = listOf(
            VisualComparisonTable(
                id = "tbl_op_syndromes",
                title = "Three Clinical Phases of Organophosphorus Toxicity",
                headers = listOf("Phase / Syndrome", "Onset", "Key Features", "Response to Atropine"),
                rows = listOf(
                    listOf("Acute Cholinergic Crisis", "Minutes – 24 hrs", "DUMBELS (pinpoint pupil, bronchorrhoea) + fasciculations + coma", "Muscarinic responds dramatically"),
                    listOf("Intermediate Syndrome", "24 – 96 hrs", "Proximal limb, neck flexor & respiratory paralysis (NMJ receptor downregulation)", "No — requires mechanical ventilation"),
                    listOf("OPIDN (Delayed Neuropathy)", "1 – 3 weeks", "Distal sensorimotor axonopathy (NTE inhibition — TOCP)", "No — physiotherapy & supportive care")
                )
            )
        ),
        memoryBooster = VisualMemoryBooster(
            mnemonics = listOf(
                VisualMnemonic("Muscarinic Features", "D - U - M - B - E - L - S", "Diarrhoea, Urination, Miosis, Bronchorrhoea/Bradycardia, Emesis, Lacrimation, Salivation"),
                VisualMnemonic("Atropinization Target", "Clear Chest, Dry Axilla, HR > 80", "NEVER rely on pupil dilation alone as the endpoint of atropinization!")
            ),
            memoryHooks = listOf(
                "Classic autopsy odor: Kerosene-like / garlic-like smell from stomach contents.",
                "Diagnostic lab test: RBC Cholinesterase (<50% of normal confirms toxicity; most specific) & Plasma pseudocholinesterase."
            ),
            examKeywords = listOf("Irreversible AChE Inhibition", "DUMBELS", "Enzyme Aging", "Atropinization Endpoint", "2-PAM", "Intermediate Syndrome", "OPIDN", "Kerosene Odor")
        ),
        clinicalSummary = "Organophosphorus poisoning is the leading suicidal agricultural poisoning seen in Indian rural casualty wards; early airway suctioning and rapid IV atropine doubling directly decide survival.",
        clinicalExamples = listOf(
            VisualClinicalExample(
                title = "Farmer Brought Frothing with Pinpoint Pupils",
                vignette = "A 32-year-old farmer presents unconscious with profuse oral frothing, bilateral lung crepitations, heart rate 46/min, muscle fasciculations, and kerosene-like odor.",
                bedsideClue = "Classic acute cholinergic crisis (Muscarinic DUMBELS + Nicotinic fasciculations).",
                clinicalAction = "Immediate suction + O2, remove contaminated clothes, start IV Atropine doubling bolus + IV Pralidoxime 2 g slow infusion."
            )
        ),
        examAnswers = VisualExamAnswers(
            exactQuestionPrompt = "Describe mechanism, clinical features, management, and autopsy findings of Organophosphorus Poisoning.",
            twoMarkAnswer = "**Mechanism:** Irreversible phosphorylation of Acetylcholinesterase (AChE) causing acetylcholine excess.\n**Antidotes:** IV Atropine (muscarinic blocker; endpoint = clear chest/dry axillae) + IV Pralidoxime/2-PAM (AChE reactivator given early before aging).",
            fiveMarkAnswer = "1. **Mechanism:** Irreversible AChE phosphorylation → excess ACh at muscarinic, nicotinic & CNS synapses.\n2. **Clinical Features:** Muscarinic (DUMBELS — bronchorrhoea, pinpoint pupils, bradycardia), Nicotinic (fasciculations, paralysis), CNS (seizures, coma); plus Intermediate syndrome (24–96h) and OPIDN (1–3 wks).\n3. **Management:** Airway/O2, decontamination, IV Atropine doubling until clear chest + IV 2-PAM early + IV Diazepam.\n4. **Autopsy Findings:** Kerosene/garlic odor, frothy blood-stained fluid at mouth/nostrils, cyanosis, oedematous lungs, congested stomach mucosa.",
            tenMarkAnswer = "1. **Classification & Examples:** Alkyl phosphates (TEPP, Malathion) & Aryl phosphates (Parathion, Chlorpyrifos, Diazinon).\n2. **Mechanism & Enzyme Aging:** Phosphorylation of esteratic site of AChE; irreversible aging prevents oxime reactivation.\n3. **Clinical Features:** Acute cholinergic crisis (Muscarinic DUMBELS, Nicotinic fasciculations/weakness, CNS coma/convulsions), Intermediate Syndrome (24–96 hrs — respiratory paralysis), OPIDN (1–3 wks — Neuropathy Target Esterase inhibition).\n4. **Diagnosis:** Clinical + RBC acetylcholinesterase (<50%, specific) & plasma pseudocholinesterase.\n5. **Step-wise Management:** ABC + high-flow O2, skin/clothes decontamination, gastric lavage with activated charcoal (if <1 hr & airway protected), IV Atropine doubling protocol (define atropinization endpoints clearly), IV Pralidoxime (1–2 g slow IV), IV Diazepam, ventilatory support.\n6. **Postmortem & Medicolegal Aspects:** Kerosene/garlic smell, froth at mouth/nostrils, pinpoint pupils (may dilate postmortem), pulmonary oedema, petechial haemorrhages; preserve stomach contents, liver, kidney, and blood (in NaF/oxalate) for chemical analysis.",
            examinerTip = "State 'Clear chest (no bronchorrhoea) is the most reliable endpoint of atropinization — NOT dilated pupils alone' and mention Intermediate Syndrome!"
        ),
        flashcards = listOf(
            VisualFlashcard("op_f1", "What is the most reliable clinical endpoint of Atropinization?", "Clear lungs (absence of bronchorrhoea/crepitations), dry axillae, HR > 80–100/min, SBP > 80 mmHg.", "Emergency"),
            VisualFlashcard("op_f2", "Which enzyme test is most specific for confirming OP poisoning?", "RBC (True) Acetylcholinesterase activity (<50% of baseline).", "Diagnostics")
        ),
        recallQuestions = listOf(
            VisualRecallQuestion("op_r1", "When does Intermediate Syndrome develop and how is it managed?", "Develops 24–96 hours post-ingestion with neck flexor, proximal limb, and respiratory muscle paralysis; managed with early mechanical ventilation (does not respond to atropine).", "Timing + Ventilation")
        ),
        textbookReference = "K.S. Narayan Reddy — Forensic Medicine & Toxicology, Chapter: Agricultural Poisons",
        workflowStatus = VisualWorkflowStatus.APPROVED_PUBLISHED,
        hasUnverifiedDiagrams = false,
        isCuratedSeed = true
    )
}
