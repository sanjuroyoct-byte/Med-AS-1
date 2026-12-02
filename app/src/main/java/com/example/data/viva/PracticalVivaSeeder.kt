package com.example.data.viva

import com.example.data.local.MedAsDao
import com.example.data.local.PracticalVivaStationEntity
import com.example.domain.model.DiagramEdgeSpec
import com.example.domain.model.DiagramNodeSpec
import com.example.domain.model.MedicalDiagramSpec
import com.example.domain.model.VivaQuestionItem
import com.example.domain.model.VivaStationCategory
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

object PracticalVivaSeeder {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun seedBundledStationsIfNeeded(dao: MedAsDao) {
        dao.insertPracticalVivaStationsIgnore(bundledStations())
    }

    fun bundledStations(nowMs: Long = System.currentTimeMillis()): List<PracticalVivaStationEntity> {
        return listOf(
            // --- ENT ---
            station(
                id = "viva_ent_tuning_fork",
                subjectId = "subj_ent",
                subjectName = "Otorhinolaryngology (ENT)",
                category = VivaStationCategory.INSTRUMENTS_SPOTTERS,
                title = "Gardiner Brown 512 Hz Tuning Fork & Hearing Tests",
                scenarioSummary = "Table viva & OSCE station on Rinne, Weber, and Absolute Bone Conduction (ABC) tests.",
                clues = listOf(
                    "Weighted prongs (512 Hz standard clinical frequency — optimal balance of decay time & minimal overtones)",
                    "Base / stem held firmly over mastoid antrum (Macewen's triangle) for bone conduction",
                    "Prongs placed 2 cm from external auditory meatus parallel to coronal plane for air conduction"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "Why is 512 Hz preferred over 128 Hz or 2048 Hz in ENT clinical practice?",
                        modelAnswer = "512 Hz lies in the speech frequency range (500–2000 Hz), decays slowly enough for comparison, and produces minimal vibration sense (unlike 128 Hz) and fewer overtones.",
                        examinerTrap = "Do not confuse vibration sense with bone conduction — 128 Hz stimulates tactile/periosteal vibration.",
                        marksOrWeight = "Spotter Q1"
                    ),
                    VivaQuestionItem(
                        prompt = "Interpret: Rinne negative on right ear, Weber lateralized to right ear, ABC normal.",
                        modelAnswer = "Right-sided Conductive Hearing Loss (e.g., CSOM, Otosclerosis, Wax, Serous Otitis Media). Weber lateralizes to the poorer ear in conductive deafness due to loss of environmental masking.",
                        examinerTrap = "Always beware of 'False Rinne Negative' in severe unilateral SNHL — confirm by Weber and masking the opposite ear with Barany noise box.",
                        marksOrWeight = "OSCE Interpretation"
                    )
                ),
                diagram = MedicalDiagramSpec(
                    id = "diag_viva_tuning_fork",
                    title = "Rinne & Weber Clinical Interpretation Flow",
                    category = "Clinical Process",
                    caption = "Draw in Viva/Practical: Tuning fork differentiation of Conductive vs Sensorineural deafness.",
                    diagramType = "CLINICAL_ALGORITHM",
                    nodes = listOf(
                        DiagramNodeSpec("tf1", "Rinne Test (AC vs BC)", "Normal = AC > BC (+ve)", "Step 1", "CLINICAL"),
                        DiagramNodeSpec("tf2", "Rinne Negative (BC > AC)", "Conductive Loss (or False -ve)", "Conductive", "PATHOLOGY"),
                        DiagramNodeSpec("tf3", "Weber Test", "Lateralizes to WORSE ear in CHL", "Step 2", "INVESTIGATION"),
                        DiagramNodeSpec("tf4", "Weber to BETTER Ear", "Confirms SNHL in worse ear", "SNHL", "NEURAL")
                    ),
                    edges = listOf(
                        DiagramEdgeSpec("tf1", "tf2", "BC > AC"),
                        DiagramEdgeSpec("tf2", "tf3", "Cross-check"),
                        DiagramEdgeSpec("tf3", "tf4", "If Rinne +ve")
                    ),
                    legendItems = listOf("512 Hz standard", "Mask opposite ear in suspected severe SNHL")
                ),
                nowMs = nowMs
            ),
            station(
                id = "viva_ent_tracheostomy",
                subjectId = "subj_ent",
                subjectName = "Otorhinolaryngology (ENT)",
                category = VivaStationCategory.INSTRUMENTS_SPOTTERS,
                title = "Fuller's / Portex Cuffed Tracheostomy Tube",
                scenarioSummary = "Identify the tracheostomy tube and defend indications, anatomical landmarks, and post-op care.",
                clues = listOf(
                    "Curved airway tube with neck flange/wings and 15 mm universal anaesthetic connector (Portex)",
                    "Low-pressure, high-volume cuff with pilot balloon (prevents aspiration & allows positive-pressure ventilation)",
                    "Metallic Fuller's biflanged or Jackson tube with inner cannula & pilot obturator"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "At which tracheal rings is a standard surgical tracheostomy performed, and what is the landmark?",
                        modelAnswer = "2nd and 3rd tracheal rings (below thyroid isthmus, which is retracted superiorly or divided). Surface landmarks: cricoid cartilage & suprasternal notch.",
                        examinerTrap = "Avoid 1st ring (causes subglottic stenosis) and avoid going too low below 4th ring (risks brachiocephalic artery injury).",
                        marksOrWeight = "Anatomy Viva"
                    ),
                    VivaQuestionItem(
                        prompt = "Enumerate 3 immediate complications and the most critical post-operative nursing rule.",
                        modelAnswer = "Immediate: Haemorrhage, apnoea (loss of hypoxic drive), subcutaneous emphysema / pneumothorax, tube displacement. Critical care: regular sterile suctioning, humidification, and keeping a spare tube + tracheal dilator at bedside.",
                        examinerTrap = "Never deflate the cuff without suctioning pooled subglottic secretions above it first.",
                        marksOrWeight = "Table Viva"
                    )
                ),
                nowMs = nowMs
            ),
            station(
                id = "viva_ent_tonsil_instruments",
                subjectId = "subj_ent",
                subjectName = "Otorhinolaryngology (ENT)",
                category = VivaStationCategory.INSTRUMENTS_SPOTTERS,
                title = "Boyle-Davis Mouth Gag & Tonsillectomy Tray",
                scenarioSummary = "Classic ENT surgical instrument spotter covering Boyle-Davis gag, Draffin bipods, and Eve's snare.",
                clues = listOf(
                    "Boyle-Davis gag: curved tongue blade with groove for endotracheal tube + upper teeth/alveolar hooks",
                    "Draffin bipod stands: two metallic rods with rings supporting the gag on Magauran plate",
                    "Waugh's long tenaculum forceps, Mollison's anterior pillar retractor + dissector"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "What is Rose's position and why is it used with Boyle-Davis mouth gag?",
                        modelAnswer = "Supine with head extended at atlanto-occipital joint and neck flexed using a sandbag under the shoulders. Keeps airway aligned, reduces venous pooling, and prevents aspiration of blood.",
                        examinerTrap = "Do not hyperextend in Down syndrome (atlanto-axial instability) or cervical spondylosis.",
                        marksOrWeight = "OT Spotter"
                    ),
                    VivaQuestionItem(
                        prompt = "Distinguish reactionary vs secondary post-tonsillectomy haemorrhage.",
                        modelAnswer = "Reactionary occurs within 24 hours (slipping of ligature / rise in BP as anaesthesia wears off -> take back to OT under GA). Secondary occurs Day 5–10 due to infection sloughing -> IV antibiotics, clot removal, hydrogen peroxide gargles.",
                        examinerTrap = "Secondary haemorrhage is managed conservatively with antibiotics first; suturing friable infected pillars tears tissue.",
                        marksOrWeight = "Examiner Favorite"
                    )
                ),
                nowMs = nowMs
            ),
            // --- OPHTHALMOLOGY ---
            station(
                id = "viva_ophth_cataract_tray",
                subjectId = "subj_ophth",
                subjectName = "Ophthalmology",
                category = VivaStationCategory.INSTRUMENTS_SPOTTERS,
                title = "Barraquer Wire Speculum & SICS/Cataract Micro-Instruments",
                scenarioSummary = "Ophthalmology surgical spotter covering speculum, crescent blade, keratome, cystotome & Sinskey hook.",
                clues = listOf(
                    "Barraquer wire speculum: lightweight spring wire blades that retract eyelids without pressing the globe",
                    "Crescent knife (tunneling sclera), 3.2 mm Keratome (anterior chamber entry), 26G bent Cystotome (CCC)",
                    "Sinskey dialer: blunt tip hook for rotating IOL into the capsular bag"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "Why is a wire speculum preferred over a rigid screw speculum in intraocular surgery?",
                        modelAnswer = "Exerts minimal external pressure on the sclera/globe, preventing raised vitreous upthrust and iris/vitreous prolapse once the eye is opened.",
                        examinerTrap = "Remember universal sterilization: autoclave stainless micro-instruments; avoid bending delicate keratome tips.",
                        marksOrWeight = "Spotter Q1"
                    ),
                    VivaQuestionItem(
                        prompt = "What is the role of Simcoe irrigation-aspiration cannula and viscoelastic (HPMC 2%)?",
                        modelAnswer = "HPMC maintains anterior chamber depth and protects corneal endothelium. Simcoe cannula aspirates residual cortical matter while simultaneously infusing BSS to keep AC formed.",
                        examinerTrap = "Always remove viscoelastic completely at the end of surgery to prevent post-op secondary IOP spike.",
                        marksOrWeight = "Table Viva"
                    )
                ),
                nowMs = nowMs
            ),
            station(
                id = "viva_ophth_glaucoma_case",
                subjectId = "subj_ophth",
                subjectName = "Ophthalmology",
                category = VivaStationCategory.CLINICAL_CASES,
                title = "Acute Angle-Closure Glaucoma vs POAG Case Viva",
                scenarioSummary = "58-year-old hypermetropic female presents with sudden severe unilateral eye pain, rainbow halos, nausea & mid-dilated fixed pupil.",
                clues = listOf(
                    "Shallow anterior chamber + vertically oval mid-dilated non-reacting pupil",
                    "Ciliary congestion + steamy oedematous cornea + stony hard globe on digital tonometry",
                    "Fellow eye typically has a narrow occludable angle on gonioscopy (Van Herick Grade 1)"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "What is the immediate emergency step-by-step medical management?",
                        modelAnswer = "1) IV Mannitol 20% (1–1.5 g/kg over 30–45 min) + Oral/IV Acetazolamide 500 mg to acutely lower IOP. 2) Topical Timolol 0.5% + Brimonidine. 3) Topical Pilocarpine 2% ONLY after IOP starts falling (< 40 mmHg, when sphincter ischaemia resolves).",
                        examinerTrap = "Pilocarpine fails in an ischaemic sphincter at IOP > 50 mmHg and worsens pupillary block if given too early.",
                        marksOrWeight = "Emergency Case"
                    ),
                    VivaQuestionItem(
                        prompt = "What is the definitive treatment for BOTH the affected eye and the fellow eye?",
                        modelAnswer = "Nd:YAG Laser Peripheral Iridotomy (LPI) in the affected eye once cornea clears, PLUS prophylactic LPI in the fellow eye.",
                        examinerTrap = "Never forget the fellow eye — 50% develop an acute attack within 5 years without prophylactic LPI.",
                        marksOrWeight = "Examiner Trap"
                    )
                ),
                diagram = MedicalDiagramSpec(
                    id = "diag_viva_angle_closure",
                    title = "Acute Angle-Closure Pupillary Block & LPI Bypass",
                    category = "Pathophysiology",
                    caption = "Draw in Practical/Viva: Iridolenticular contact -> aqueous trapped behind iris -> iris bombe -> trabecular block.",
                    diagramType = "DISEASE_MECHANISM",
                    nodes = listOf(
                        DiagramNodeSpec("ac1", "Pupillary Block", "Lens-iris contact in mid-dilation", "Trigger", "ANATOMY"),
                        DiagramNodeSpec("ac2", "Iris Bombe", "Posterior aqueous pushes peripheral iris forward", "Mechanism", "PATHOLOGY"),
                        DiagramNodeSpec("ac3", "Trabecular Occlusion", "Sudden IOP spike > 50 mmHg + corneal oedema", "Emergency", "CLINICAL"),
                        DiagramNodeSpec("ac4", "Nd:YAG LPI Bypass", "Creates alternate aqueous path (both eyes)", "Definitive", "TREATMENT")
                    ),
                    edges = listOf(
                        DiagramEdgeSpec("ac1", "ac2", "Traps aqueous"),
                        DiagramEdgeSpec("ac2", "ac3", "Closes angle"),
                        DiagramEdgeSpec("ac3", "ac4", "After Mannitol + Acetazolamide")
                    ),
                    legendItems = listOf("Give Pilocarpine ONLY after IOP < 40 mmHg", "Prophylactic LPI in fellow eye")
                ),
                nowMs = nowMs
            ),
            // --- FMT ---
            station(
                id = "viva_fmt_rigor_vs_spasm",
                subjectId = "subj_fmt_y3",
                subjectName = "Forensic Medicine & Toxicology (TM)",
                category = VivaStationCategory.VIVA_VOCE,
                title = "Rigor Mortis vs Cadaveric Spasm & Time Since Death",
                scenarioSummary = "High-yield FMT table viva differentiating postmortem stiffening, rule of 12, and medicolegal significance.",
                clues = listOf(
                    "Rigor mortis: ATP depletion -> irreversible actin-myosin cross-bridging; follows Nysten's rule (involuntary then voluntary muscles)",
                    "Cadaveric spasm: instant ante-mortem contraction in extreme stress/drowning/suicide; involves single muscle group",
                    "Rule of 12 (temperate/India adaptation): 1–2 hrs onset, ~12 hrs full development, stays 12 hrs, passes off in 12 hrs"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "How can you distinguish cadaveric spasm from rigor mortis at autopsy or crime scene?",
                        modelAnswer = "Cadaveric spasm appears instantaneously at moment of death (no primary flaccidity), affects localized voluntary group (e.g., hand firmly gripping weapon/weeds), and requires extreme force to break — cannot be simulated postmortem.",
                        examinerTrap = "Do not state that rigor mortis indicates manner of death — ONLY cadaveric spasm gives strong corroborative evidence of suicide/homicide/drowning.",
                        marksOrWeight = "FMT Core Viva"
                    ),
                    VivaQuestionItem(
                        prompt = "Name 3 conditions mimicking rigor mortis.",
                        modelAnswer = "Heat stiffening (> 65°C pugilistic attitude due to protein coagulation), Cold stiffening (< 0°C freezing of tissue fluids), and Gas stiffening (putrefactive inflation).",
                        examinerTrap = "Pugilistic attitude in burnt bodies is NOT antemortem defense posture — it happens in postmortem burns too.",
                        marksOrWeight = "Spotter Viva"
                    )
                ),
                nowMs = nowMs
            ),
            station(
                id = "viva_fmt_organophosphate",
                subjectId = "subj_fmt_y3",
                subjectName = "Forensic Medicine & Toxicology (TM)",
                category = VivaStationCategory.CLINICAL_CASES,
                title = "Organophosphate Poisoning & Autopsy Toxicology Viva",
                scenarioSummary = "Young adult brought with pinpoint pupils (miosis), bronchorrhoea, fasciculations, bradycardia & garlic/kerosene breath.",
                clues = listOf(
                    "Muscarinic (DUMBELS): Diarrhoea, Urination, Miosis, Bronchospasm/Bronchorrhoea, Emesis, Lacrimation, Salivation",
                    "Nicotinic: muscle fasciculations -> paralysis, tachycardia/hypertension initially",
                    "RBC acetylcholinesterase (AChE) depression (< 50% confirms; most sensitive)"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "What is the exact antidote regimen and clinical end-point of atropinization?",
                        modelAnswer = "IV Atropine bolus (2–5 mg, doubling every 5 min until atropinization) PLUS IV Pralidoxime (PAM 1–2 g over 30 min, given early before enzyme aging). Endpoint of atropinization: clear chest (no bronchorrhoea), dry axillae, HR > 80–100/min, dilated pupils.",
                        examinerTrap = "Always oxygenate/suction airway BEFORE atropine in hypoxic patients to prevent fatal ventricular arrhythmias, and remember PAM is contraindicated in carbamate poisoning.",
                        marksOrWeight = "Toxicology Viva"
                    )
                ),
                diagram = MedicalDiagramSpec(
                    id = "diag_viva_op_tox",
                    title = "Organophosphate AChE Phosphorylation & Antidote Targets",
                    category = "Disease Mechanism",
                    caption = "Draw in FMT Viva: Irreversible phosphorylation of AChE -> ACh accumulation -> Atropine vs Pralidoxime.",
                    diagramType = "DISEASE_MECHANISM",
                    nodes = listOf(
                        DiagramNodeSpec("op1", "OP Phosphorylates AChE", "ACh accumulates at synapses (Muscarinic + Nicotinic)", "Toxin", "PATHOLOGY"),
                        DiagramNodeSpec("op2", "Muscarinic Crisis", "DUMBELS: Bronchorrhoea, Miosis, Bradycardia", "Atropine Target", "CLINICAL"),
                        DiagramNodeSpec("op3", "Nicotinic Junction", "Fasciculations -> Neuromuscular paralysis", "PAM Target", "NEURAL"),
                        DiagramNodeSpec("op4", "Atropine + Pralidoxime", "Atropine blocks M-receptors; PAM reactivates AChE pre-aging", "Antidotes", "TREATMENT")
                    ),
                    edges = listOf(
                        DiagramEdgeSpec("op1", "op2", "M1–M3"),
                        DiagramEdgeSpec("op1", "op3", "NMJ"),
                        DiagramEdgeSpec("op2", "op4", "Oxygenate first!"),
                        DiagramEdgeSpec("op3", "op4", "Give early")
                    ),
                    legendItems = listOf("Clear lungs = key atropinization endpoint", "Avoid PAM in carbamates")
                ),
                nowMs = nowMs
            ),
            // --- COMMUNITY MEDICINE / PSM ---
            station(
                id = "viva_psm_biostats_2x2",
                subjectId = "subj_psm",
                subjectName = "Community Medicine / PSM",
                category = VivaStationCategory.SPECIMENS_BIOSTATS,
                title = "Screening Test Evaluation (2×2 Contingency Table)",
                scenarioSummary = "Calculate & interpret Sensitivity, Specificity, PPV, NPV, and effect of disease prevalence.",
                clues = listOf(
                    "Row 1 (Test +): True Positive (a) | False Positive (b)",
                    "Row 2 (Test -): False Negative (c) | True Negative (d)",
                    "Sensitivity = a/(a+c); Specificity = d/(b+d); PPV = a/(a+b); NPV = d/(c+d)"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "Which validity metrics depend on disease prevalence, and how?",
                        modelAnswer = "Positive Predictive Value (PPV) and Negative Predictive Value (NPV) depend on prevalence: as prevalence increases, PPV increases and NPV decreases. Sensitivity and Specificity are intrinsic properties of the test and are independent of prevalence.",
                        examinerTrap = "Do not say Sensitivity changes with prevalence — only PPV & NPV change!",
                        marksOrWeight = "PSM Practical"
                    ),
                    VivaQuestionItem(
                        prompt = "When do you need a test with very high Sensitivity vs very high Specificity?",
                        modelAnswer = "High Sensitivity (SnNOut — Negative rules out): screening programs & fatal treatable diseases (e.g., HIV blood bank screening) to minimize False Negatives. High Specificity (SpPIn — Positive rules in): confirmatory tests before risky/stigmatizing treatment.",
                        examinerTrap = "Serial testing increases Specificity & PPV; Parallel testing increases Sensitivity.",
                        marksOrWeight = "Viva Q2"
                    )
                ),
                diagram = MedicalDiagramSpec(
                    id = "diag_viva_psm_2x2",
                    title = "2×2 Screening Evaluation Matrix",
                    category = "Comparison Chart",
                    caption = "Draw in Practical/Viva: 2x2 table linking Sensitivity, Specificity, PPV, and NPV.",
                    diagramType = "CLASSIFICATION_TREE",
                    nodes = listOf(
                        DiagramNodeSpec("m1", "Disease Present (a + c)", "Sensitivity = a / (a+c)", "Gold Standard +", "PATHOLOGY"),
                        DiagramNodeSpec("m2", "Disease Absent (b + d)", "Specificity = d / (b+d)", "Gold Standard -", "ANATOMY"),
                        DiagramNodeSpec("m3", "Test Positive (a + b)", "PPV = a / (a+b)", "Prevalence Dependent", "CLINICAL"),
                        DiagramNodeSpec("m4", "Test Negative (c + d)", "NPV = d / (c+d)", "Prevalence Dependent", "INVESTIGATION")
                    ),
                    edges = listOf(
                        DiagramEdgeSpec("m1", "m3", "a = True +ve"),
                        DiagramEdgeSpec("m2", "m4", "d = True -ve")
                    ),
                    legendItems = listOf("SnNOut = High Sensitivity", "SpPIn = High Specificity")
                ),
                nowMs = nowMs
            ),
            station(
                id = "viva_psm_cold_chain_vvm",
                subjectId = "subj_psm",
                subjectName = "Community Medicine / PSM",
                category = VivaStationCategory.INSTRUMENTS_SPOTTERS,
                title = "Cold Chain Equipment, Ice-Lined Refrigerator & VVM",
                scenarioSummary = "Identify ILR temperature range, Vaccine Vial Monitor stages, and heat/freeze-sensitive vaccines.",
                clues = listOf(
                    "Ice-Lined Refrigerator (ILR) at PHC maintains +2°C to +8°C (holds temperature up to 72 hrs during power cut)",
                    "VVM heat-sensitive square inside purple circle: Discard if inner square matches or is darker than outer circle (Stage 3 & 4)",
                    "Shake test checks freeze damage in T-series vaccines (DPT, TT/Td, Hep B, Pentavalent)"
                ),
                questions = listOf(
                    VivaQuestionItem(
                        prompt = "Which vaccines are stored at the bottom of an ILR vs the top basket, and why?",
                        modelAnswer = "Bottom (coldest): OPV, BCG, Measles/MR, Rotavirus (heat-sensitive). Top basket (+4°C to +8°C): Pentavalent, DPT, Td, Hepatitis B, IPV (freeze-sensitive — must NEVER freeze).",
                        examinerTrap = "OPV is the most heat-sensitive vaccine; Hep B / Pentavalent / DPT are freeze-sensitive (never place in freezer compartment).",
                        marksOrWeight = "Spotter Favorite"
                    )
                ),
                nowMs = nowMs
            )
        )
    }

    private fun station(
        id: String,
        subjectId: String,
        subjectName: String,
        category: VivaStationCategory,
        title: String,
        scenarioSummary: String,
        clues: List<String>,
        questions: List<VivaQuestionItem>,
        diagram: MedicalDiagramSpec? = null,
        nowMs: Long
    ): PracticalVivaStationEntity {
        return PracticalVivaStationEntity(
            id = id,
            subjectId = subjectId,
            subjectName = subjectName,
            category = category.name,
            title = title,
            scenarioSummary = scenarioSummary,
            identificationCluesJson = json.encodeToString(ListSerializer(String.serializer()), clues),
            questionsJson = json.encodeToString(ListSerializer(VivaQuestionItem.serializer()), questions),
            diagramJson = diagram?.let { json.encodeToString(MedicalDiagramSpec.serializer(), it) },
            isMastered = false,
            isCustomOrAi = false,
            createdAtEpochMs = nowMs
        )
    }
}
