package com.example.data.clinical

data class ClinicalCaseStage(
    val stepTitle: String,
    val clinicalNarrative: String,
    val vitalsOrData: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val rationale: String
)

data class ClinicalCaseScenario(
    val id: String,
    val title: String,
    val subjectName: String,
    val difficulty: String,
    val chiefComplaint: String,
    val stages: List<ClinicalCaseStage>,
    val takeawayPearl: String
)

object ClinicalCaseProvider {

    val cases: List<ClinicalCaseScenario> = listOf(
        ClinicalCaseScenario(
            id = "case_stemi_01",
            title = "Crushing Retrosternal Chest Pain in Emergency",
            subjectName = "Medicine",
            difficulty = "Core Ward",
            chiefComplaint = "58M • 1 hr chest pain, diaphoresis, radiation to jaw",
            stages = listOf(
                ClinicalCaseStage(
                    stepTitle = "Step 1: Initial Triage & Vitals",
                    clinicalNarrative = "A 58-year-old smoker with diabetes arrives clutching his chest, pale and sweating profusely.",
                    vitalsOrData = "BP: 102/68 mmHg • HR: 104/min • SpO2: 96% RA • RR: 22/min",
                    prompt = "What is your first diagnostic action within 10 minutes of arrival?",
                    options = listOf(
                        "12-lead ECG immediately",
                        "Wait for serum Troponin-I result first",
                        "Order urgent outpatient Echocardiography",
                        "Administer oral antacid and observe 1 hour"
                    ),
                    correctIndex = 0,
                    rationale = "In suspected Acute Coronary Syndrome, a 12-lead ECG must be acquired and interpreted within 10 minutes; never delay for Troponin if STEMI is present."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 2: ECG Interpretation",
                    clinicalNarrative = "The 12-lead ECG shows 5 mm convex ST elevation in leads V1–V4 with reciprocal ST depression in II, III, aVF.",
                    vitalsOrData = "ECG: Anterior ST elevation V1–V4 • Chest clear, S1/S2 normal",
                    prompt = "Which coronary artery is most likely occluded?",
                    options = listOf(
                        "Left Anterior Descending (LAD) artery",
                        "Right Coronary Artery (RCA)",
                        "Left Circumflex (LCx) isolated",
                        "Posterior Descending Artery"
                    ),
                    correctIndex = 0,
                    rationale = "Anterior leads V1–V4 correspond to the anteroseptal/anterior left ventricular wall supplied by the LAD."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 3: Immediate Medical Therapy",
                    clinicalNarrative = "Patient has no history of GI bleed or aspirin allergy. PCI lab is 20 minutes away.",
                    vitalsOrData = "SpO2: 96% (No routine O2 needed if >=90%)",
                    prompt = "Which loading regimen is indicated immediately?",
                    options = listOf(
                        "Chewable Aspirin 325 mg + P2Y12 inhibitor (Ticagrelor/Clopidogrel) + High-intensity Statin",
                        "Digoxin IV + Propranolol IV bolus",
                        "IV Furosemide 80 mg stat",
                        "Oral Warfarin 5 mg alone"
                    ),
                    correctIndex = 0,
                    rationale = "Dual antiplatelet therapy (DAPT) + anticoagulation + high-intensity statin prepares the patient for urgent reperfusion."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 4: Definitive Reperfusion",
                    clinicalNarrative = "Catheterization laboratory can achieve wire-crossing within 45 minutes.",
                    vitalsOrData = "Symptom onset: 75 minutes ago",
                    prompt = "What is the preferred definitive reperfusion strategy?",
                    options = listOf(
                        "Primary Percutaneous Coronary Intervention (PCI)",
                        "Delayed elective angiography after 7 days",
                        "Streptokinase after 24 hours",
                        "Conservative medical therapy alone"
                    ),
                    correctIndex = 0,
                    rationale = "Primary PCI (door-to-balloon <= 90 min) yields higher patency and lower intracranial bleed risk than fibrinolysis."
                )
            ),
            takeawayPearl = "Door-to-ECG <= 10 min • Anterior STEMI = LAD • Primary PCI <= 90 min beats fibrinolysis when available."
        ),
        ClinicalCaseScenario(
            id = "case_ent_mastoiditis",
            title = "Post-Aural Swelling & Fever in a Child",
            subjectName = "ENT",
            difficulty = "High-Yield Prof",
            chiefComplaint = "9M • Earache, high fever, pinna pushed forward",
            stages = listOf(
                ClinicalCaseStage(
                    stepTitle = "Step 1: Focused Clinical Exam",
                    clinicalNarrative = "A 9-year-old boy had 10 days of purulent right otorrhea that suddenly stopped, followed by fever and swelling behind the ear.",
                    vitalsOrData = "Temp: 39.1 C • HR: 118/min • Pinna displaced downwards & forwards",
                    prompt = "Which finding strongly differentiates acute mastoiditis from furunculosis of the ear canal?",
                    options = listOf(
                        "Obliteration of retroauricular groove & tenderness over Macewen triangle",
                        "Severe pain on pulling the tragus (tragus sign positive)",
                        "Painless cervical lymphadenopathy only",
                        "Normal tympanic membrane mobility"
                    ),
                    correctIndex = 0,
                    rationale = "Mastoiditis causes tenderness over Macewen's suprameatal triangle and sagging of posterosuperior meatal wall, whereas furuncle spares the groove/mastoid tip and shows intense tragal tenderness."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 2: Imaging Workup",
                    clinicalNarrative = "Fluctuant subperiosteal abscess is suspected behind the right ear.",
                    vitalsOrData = "WBC: 18,400/mm3 • CRP: 92 mg/L",
                    prompt = "Which imaging confirms coalescent mastoiditis and rules out intracranial extension?",
                    options = listOf(
                        "HRCT Temporal Bone with contrast",
                        "Ultrasound neck alone",
                        "Plain X-ray Waters view",
                        "Pure tone audiometry alone"
                    ),
                    correctIndex = 0,
                    rationale = "HRCT temporal bone demonstrates coalescence/breakdown of mastoid air cell septa and detects sigmoid sinus thrombosis or epidural abscess."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 3: Definitive Management",
                    clinicalNarrative = "HRCT confirms subperiosteal abscess with coalescent mastoiditis without intracranial mass.",
                    vitalsOrData = "IV Ceftriaxone + Vancomycin initiated",
                    prompt = "What is the definitive surgical treatment alongside IV antibiotics?",
                    options = listOf(
                        "Cortical Mastoidectomy (Schwartze operation) + Abscess drainage",
                        "Oral amoxicillin outpatient only",
                        "Radical neck dissection",
                        "Stapedotomy"
                    ),
                    correctIndex = 0,
                    rationale = "Coalescent mastoiditis with subperiosteal abscess requires cortical mastoidectomy (simple/Schwartze) + myringotomy/drainage plus culture-guided IV antibiotics."
                )
            ),
            takeawayPearl = "Ironing out of mastoid periosteum + sagging posterosuperior canal wall = Coalescent Acute Mastoiditis -> Cortical Mastoidectomy."
        ),
        ClinicalCaseScenario(
            id = "case_oph_glaucoma",
            title = "Sudden Painful Red Eye & Colored Halos",
            subjectName = "Ophthalmology",
            difficulty = "Emergency",
            chiefComplaint = "64F • Severe headache, vomiting, dim vision OS",
            stages = listOf(
                ClinicalCaseStage(
                    stepTitle = "Step 1: Bedside Ocular Exam",
                    clinicalNarrative = "A 64-year-old hypermetropic woman had severe left eye pain and vomiting after watching TV in a dark room.",
                    vitalsOrData = "VA OS: Hand movements • Cornea: Steamy/edematous • Pupil: 6 mm vertical fixed",
                    prompt = "What is the hallmark intraocular pressure finding on applanation/digital tonometry?",
                    options = listOf(
                        "Stony hard globe (IOP 55–70 mmHg)",
                        "Hypotony (IOP < 6 mmHg)",
                        "Normal IOP (14 mmHg) with flare",
                        "Proptosis with bruit"
                    ),
                    correctIndex = 0,
                    rationale = "Acute pupillary block causes sudden iris bombe occlusion of the trabecular meshwork, spiking IOP to 50–70 mmHg."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 2: Emergency Pharmacotherapy",
                    clinicalNarrative = "You must urgently dehydrate the vitreous and reduce aqueous humor formation.",
                    vitalsOrData = "BP: 146/88 mmHg • Serum creatinine normal",
                    prompt = "Which emergency regimen is indicated right away?",
                    options = listOf(
                        "IV Mannitol 20% + IV/Oral Acetazolamide + Topical Timolol",
                        "Topical Atropine 1% + Homatropine",
                        "Warm compresses and oral NSAIDs only",
                        "Topical Fluorescein + Tobramycin drops only"
                    ),
                    correctIndex = 0,
                    rationale = "Systemic hyperosmotic (Mannitol) + Acetazolamide rapidly drop IOP so the ischemic sphincter responds to subsequent Pilocarpine."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 3: Definitive Prophylaxis",
                    clinicalNarrative = "IOP falls to 18 mmHg and cornea clears. The fellow right eye also has a shallow anterior chamber on gonioscopy.",
                    vitalsOrData = "Right eye asymptomatic, Van Herick Grade 1",
                    prompt = "What definitive procedure is performed in BOTH eyes?",
                    options = listOf(
                        "Nd:YAG Laser Peripheral Iridotomy (LPI) in both eyes",
                        "Enucleation of left eye",
                        "Panretinal photocoagulation",
                        "Pterygium excision"
                    ),
                    correctIndex = 0,
                    rationale = "Laser peripheral iridotomy creates an alternate aqueous pathway bypassing pupillary block; prophylactic LPI in the fellow eye is mandatory."
                )
            ),
            takeawayPearl = "Vertically oval mid-dilated pupil + stony hard eye + shallow AC = Acute Angle Closure -> IV Mannitol/Acetazolamide then bilateral LPI."
        ),
        ClinicalCaseScenario(
            id = "case_surg_trauma",
            title = "Polytrauma & Respiratory Distress",
            subjectName = "Surgery",
            difficulty = "ATLS Emergency",
            chiefComplaint = "27M • Motorcycle crash, dyspnea, chest wall bruising",
            stages = listOf(
                ClinicalCaseStage(
                    stepTitle = "Step 1: Primary Survey (ATLS ABCDE)",
                    clinicalNarrative = "Patient is agitated and cyanosed. Neck veins are engorged, trachea shifted to the right, left chest silent and hyperresonant.",
                    vitalsOrData = "BP: 74/46 mmHg • HR: 136/min • SpO2: 81%",
                    prompt = "What is the life-threatening diagnosis?",
                    options = listOf(
                        "Left-sided Tension Pneumothorax",
                        "Splenic rupture alone",
                        "Simple rib fracture",
                        "Fat embolism syndrome"
                    ),
                    correctIndex = 0,
                    rationale = "Obstructive shock + unilateral absent breath sounds + hyperresonance + contralateral tracheal shift defines tension pneumothorax."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 2: Immediate Intervention",
                    clinicalNarrative = "Airway is patent; no X-ray machine is immediately in bay.",
                    vitalsOrData = "SpO2 dropping to 76%",
                    prompt = "Which immediate action reverses the obstructive shock?",
                    options = listOf(
                        "Immediate needle/finger decompression on the LEFT chest (4th/5th ICS anterior/midaxillary line)",
                        "Send for portable CXR before intervention",
                        "Give 2 L rapid colloid without chest decompression",
                        "Perform CT trauma pan-scan"
                    ),
                    correctIndex = 0,
                    rationale = "ATLS prohibits waiting for imaging in tension pneumothorax; decompress immediately and insert a left intercostal chest tube."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 3: Tube Thoracostomy Follow-Up",
                    clinicalNarrative = "Left chest tube inserted in the triangle of safety drains air initially and BP recovers to 112/74 mmHg. Notice blood drainage starts at 1,600 mL immediately.",
                    vitalsOrData = "Immediate ICD blood output: 1,600 mL",
                    prompt = "What does >1,500 mL immediate blood in the chest drain indicate?",
                    options = listOf(
                        "Massive hemothorax requiring urgent surgical thoracotomy",
                        "Clamp the chest tube permanently",
                        "Remove chest tube immediately",
                        "Normal post-decompression output"
                    ),
                    correctIndex = 0,
                    rationale = "Massive hemothorax (>=1,500 mL immediate drainage or >=200 mL/hr for 2–4 hrs) requires resuscitation + urgent thoracotomy."
                )
            ),
            takeawayPearl = "Triangle of safety: Anterior border of latissimus dorsi, lateral border of pectoralis major, line superior to nipple (5th ICS)."
        ),
        ClinicalCaseScenario(
            id = "case_med_dka",
            title = "Polydipsia, Kussmaul Breathing & Abdominal Pain",
            subjectName = "Medicine",
            difficulty = "ICU / Emergency",
            chiefComplaint = "19F • Vomiting, fruity breath, drowsiness",
            stages = listOf(
                ClinicalCaseStage(
                    stepTitle = "Step 1: Bedside Labs & ABG",
                    clinicalNarrative = "A 19-year-old with Type 1 DM stopped insulin 2 days ago during viral gastroenteritis.",
                    vitalsOrData = "RBS: 460 mg/dL • pH: 7.12 • HCO3-: 9 mEq/L • Na+: 132 • K+: 4.2 • Ketones: +++",
                    prompt = "Calculate the primary acid-base pattern.",
                    options = listOf(
                        "High Anion Gap Metabolic Acidosis (HAGMA)",
                        "Respiratory alkalosis",
                        "Metabolic alkalosis",
                        "Normal anion gap acidosis"
                    ),
                    correctIndex = 0,
                    rationale = "DKA accumulates beta-hydroxybutyrate and acetoacetate, lowering HCO3- with an elevated anion gap."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 2: Priority #1 Resuscitation",
                    clinicalNarrative = "Mucous membranes are parched, BP 88/54 mmHg, HR 124/min.",
                    vitalsOrData = "Serum K+: 4.2 mEq/L",
                    prompt = "What is the FIRST intervention before starting IV Regular Insulin?",
                    options = listOf(
                        "Rapid Isotonic 0.9% Normal Saline resuscitation (1 L in first hour)",
                        "IV Sodium Bicarbonate bolus immediately",
                        "High-dose subcutaneous glargine only",
                        "Furosemide IV"
                    ),
                    correctIndex = 0,
                    rationale = "Volume restoration with 0.9% NaCl restores renal perfusion, clears ketones, and reduces counter-regulatory hormones."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 3: Potassium & Insulin Rule",
                    clinicalNarrative = "After 1 L NS, repeat serum K+ is 3.1 mEq/L and urine output is adequate.",
                    vitalsOrData = "RBS: 410 mg/dL • K+: 3.1 mEq/L",
                    prompt = "How do you manage insulin and potassium now?",
                    options = listOf(
                        "Hold insulin transiently and add IV KCl (20–30 mEq/L) until K+ >= 3.3 mEq/L",
                        "Give double IV insulin bolus immediately",
                        "Avoid potassium entirely",
                        "Stop all IV fluids"
                    ),
                    correctIndex = 0,
                    rationale = "Insulin drives K+ into cells; starting insulin when K+ < 3.3 mEq/L risks fatal hypokalemic arrhythmias."
                )
            ),
            takeawayPearl = "DKA order: Fluids (0.9% NS) -> Check/Correct K+ (>3.3) -> Regular Insulin infusion (0.1 U/kg/hr) -> Add D5W when glucose <200."
        ),
        ClinicalCaseScenario(
            id = "case_fmt_op",
            title = "Pesticide Ingestion in Casualty",
            subjectName = "Forensic Medicine",
            difficulty = "Toxicology",
            chiefComplaint = "35M • Frothing at mouth, sweating, lacrimation",
            stages = listOf(
                ClinicalCaseStage(
                    stepTitle = "Step 1: Toxidrome Recognition",
                    clinicalNarrative = "Farmer brought 45 min after ingesting agricultural liquid. Staff note kerosene/garlic odor.",
                    vitalsOrData = "HR: 42/min • BP: 90/60 • Pupils: 1 mm pinpoint • Crackles both lungs",
                    prompt = "Which receptor overload causes bronchorrhea and bradycardia?",
                    options = listOf(
                        "Muscarinic acetylcholine excess (M2/M3)",
                        "Nicotinic blockade only",
                        "GABA-A activation",
                        "Beta-2 receptor stimulation"
                    ),
                    correctIndex = 0,
                    rationale = "Irreversible AChE phosphorylation spikes synaptic acetylcholine causing muscarinic (DUMBBELLS) and nicotinic (fasciculations) toxicity."
                ),
                ClinicalCaseStage(
                    stepTitle = "Step 2: Antidote Protocol",
                    clinicalNarrative = "Decontamination of skin/clothing done and O2 started.",
                    vitalsOrData = "Copious bronchial secretions impairing ventilation",
                    prompt = "What determines adequate atropinization?",
                    options = listOf(
                        "Clear lung fields on auscultation, dry axillae & HR > 80/min",
                        "Exact return of 4 mm pupils only",
                        "Stopping after a single 0.6 mg dose",
                        "Waiting for blood cholinesterase assay"
                    ),
                    correctIndex = 0,
                    rationale = "Titrate IV Atropine aggressively (doubling every 5 min) to dry tracheobronchial secretions; add Pralidoxime early to reactivate AChE."
                )
            ),
            takeawayPearl = "Atropine reverses muscarinic signs; Pralidoxime (2-PAM) reverses nicotinic muscle weakness before 'aging' occurs."
        )
    )
}
