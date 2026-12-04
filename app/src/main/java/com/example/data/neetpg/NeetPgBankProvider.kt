package com.example.data.neetpg

data class NeetPgQuestion(
    val id: String,
    val subjectName: String,
    val topicTag: String,
    val isPyq: Boolean,
    val pyqExamTag: String,
    val isClinicalVignette: Boolean,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val highYieldPearl: String
)

object NeetPgBankProvider {

    val questions: List<NeetPgQuestion> = listOf(
        NeetPgQuestion(
            id = "pg_ent_01",
            subjectName = "ENT",
            topicTag = "Cholesteatoma & CSOM",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "A 24-year-old man presents with foul-smelling, scanty right ear discharge for 2 years. Otoscopy shows an attic perforation with pearly white debris. Which structure is most commonly eroded first by an attic cholesteatoma?",
            options = listOf(
                "Long process of incus",
                "Handle of malleus",
                "Footplate of stapes",
                "Promontory of cochlea"
            ),
            correctIndex = 0,
            explanation = "Attic cholesteatoma erodes ossicles via enzymatic bone resorption (osteoclasts/collagenase). The long process of the incus has a precarious blood supply and is the most commonly and earliest eroded ossicular part.",
            highYieldPearl = "Fistula test positive + vertigo + atticoantral CSOM -> Lateral semicircular canal erosion."
        ),
        NeetPgQuestion(
            id = "pg_ent_02",
            subjectName = "ENT",
            topicTag = "Juvenile Nasopharyngeal Angiofibroma",
            isPyq = true,
            pyqExamTag = "INI-CET 2023",
            isClinicalVignette = true,
            stem = "A 15-year-old boy presents with recurrent profuse painless unilateral epistaxis and nasal obstruction. CECT shows bowing of the posterior wall of the maxillary sinus. What is the single absolute contraindication in management?",
            options = listOf(
                "Preoperative biopsy",
                "Contrast-enhanced MRI",
                "Preoperative embolization",
                "Endoscopic excision"
            ),
            correctIndex = 0,
            explanation = "Juvenile nasopharyngeal angiofibroma (JNA) shows the Holman-Miller sign (anterior bowing of posterior maxillary wall) and lacks a contractile muscular layer in its vessels, so office biopsy can cause catastrophic hemorrhage.",
            highYieldPearl = "Investigation of choice: CECT nose & PNS; Treatment of choice: Surgical excision after embolization."
        ),
        NeetPgQuestion(
            id = "pg_ent_03",
            subjectName = "ENT",
            topicTag = "Acoustic Neuroma",
            isPyq = false,
            pyqExamTag = "High-Yield Clinical",
            isClinicalVignette = true,
            stem = "A 48-year-old woman reports progressive unilateral sensorineural hearing loss, tinnitus, and absent corneal reflex on the left side. Which cranial nerve is involved earliest in a cerebellopontine angle vestibular schwannoma?",
            options = listOf(
                "CN V (Trigeminal) after CN VIII",
                "CN VII (Facial)",
                "CN IX (Glossopharyngeal)",
                "CN VI (Abducens)"
            ),
            correctIndex = 0,
            explanation = "Vestibular schwannoma arises from the inferior vestibular division of CN VIII. As it expands in the CP angle, CN V is compressed first clinically (loss of corneal reflex), whereas CN VII stretches remarkably before showing palsy.",
            highYieldPearl = "Bilateral vestibular schwannomas are diagnostic of Neurofibromatosis Type 2 (NF2, chromosome 22q)."
        ),
        NeetPgQuestion(
            id = "pg_oph_01",
            subjectName = "Ophthalmology",
            topicTag = "Acute Angle Closure",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = true,
            stem = "A 62-year-old hypermetropic woman develops severe unilateral ocular pain, colored halos, nausea, a stony hard globe, and a vertically oval mid-dilated non-reactive pupil after sitting in a dark cinema. What is the immediate first-line drug to rapidly lower IOP?",
            options = listOf(
                "Intravenous Mannitol 20% + Acetazolamide",
                "Topical Atropine 1%",
                "Topical Tropicamide",
                "Oral Prednisolone"
            ),
            correctIndex = 0,
            explanation = "Acute primary angle-closure glaucoma requires urgent IOP reduction using IV hyperosmotic agents (Mannitol 20%) and systemic carbonic anhydrase inhibitors (Acetazolamide), followed by topical Pilocarpine once IOP drops and definitive Nd:YAG laser peripheral iridotomy.",
            highYieldPearl = "Mydriatics like Atropine or Tropicamide worsen pupillary block and are strictly contraindicated."
        ),
        NeetPgQuestion(
            id = "pg_oph_02",
            subjectName = "Ophthalmology",
            topicTag = "Diabetic Retinopathy",
            isPyq = true,
            pyqExamTag = "NEET-PG 2022",
            isClinicalVignette = false,
            stem = "What is the earliest ophthalmoscopically detectable clinical sign of Non-Proliferative Diabetic Retinopathy (NPDR)?",
            options = listOf(
                "Microaneurysms",
                "Neovascularization of the disc (NVD)",
                "Hard exudates",
                "Cotton wool spots"
            ),
            correctIndex = 0,
            explanation = "Pericyte loss weakens retinal capillary walls, producing saccular outpouchings (microaneurysms) in the inner nuclear layer as the earliest clinical sign of NPDR.",
            highYieldPearl = "Neovascularization (NVD/NVE) defines Proliferative Diabetic Retinopathy; Panretinal photocoagulation (PRP) is indicated."
        ),
        NeetPgQuestion(
            id = "pg_psm_01",
            subjectName = "Community Medicine",
            topicTag = "Biostatistics & Screening",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "A new rapid antigen test for dengue has 90% sensitivity and 80% specificity. If this test is applied in a monsoon outbreak where disease prevalence triples, what happens to its Positive Predictive Value (PPV)?",
            options = listOf(
                "Increases",
                "Decreases",
                "Remains unchanged",
                "Cannot be determined without sample size"
            ),
            correctIndex = 0,
            explanation = "Sensitivity and specificity are intrinsic test properties independent of prevalence, whereas Positive Predictive Value (PPV) is directly proportional to disease prevalence in the tested population.",
            highYieldPearl = "Higher prevalence -> Higher PPV and Lower NPV."
        ),
        NeetPgQuestion(
            id = "pg_psm_02",
            subjectName = "Community Medicine",
            topicTag = "Epidemiology Study Designs",
            isPyq = true,
            pyqExamTag = "INI-CET 2024",
            isClinicalVignette = false,
            stem = "Which bias is most effectively minimized by random allocation (randomization) in a Randomized Controlled Trial?",
            options = listOf(
                "Selection bias and confounding",
                "Recall bias",
                "Berkson's bias",
                "Hawthorne effect"
            ),
            correctIndex = 0,
            explanation = "Randomization ensures each participant has an equal chance of entering intervention or control arms, balancing both known and unknown confounders and eliminating selection bias.",
            highYieldPearl = "Blinding eliminates ascertainment/observer bias and subject reporting bias."
        ),
        NeetPgQuestion(
            id = "pg_psm_03",
            subjectName = "Community Medicine",
            topicTag = "Immunization & Cold Chain",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = false,
            stem = "Which vaccine under the Universal Immunization Programme (UIP) is most sensitive to freezing (freeze-sensitive) and must NEVER be kept in the deep freezer?",
            options = listOf(
                "Hepatitis B / Pentavalent (DPT-HepB-Hib)",
                "BCG",
                "Oral Polio Vaccine (OPV)",
                "Measles-Rubella (MR)"
            ),
            correctIndex = 0,
            explanation = "Aluminium-adjuvanted vaccines (Hepatitis B, Pentavalent, DPT, TT/Td) are freeze-sensitive and lose potency permanently if frozen; evaluate suspected freezing with the Shake Test.",
            highYieldPearl = "Most heat-sensitive UIP vaccine: OPV (followed by Measles/BCG)."
        ),
        NeetPgQuestion(
            id = "pg_fmt_01",
            subjectName = "Forensic Medicine",
            topicTag = "Asphyxial Deaths",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "On medicolegal autopsy, an oblique ligature mark sits high in the neck above the thyroid cartilage, is incomplete posteriorly, and is accompanied by a pale glistening subcutaneous tissue beneath the groove. What is the most likely manner of death?",
            options = listOf(
                "Hanging",
                "Ligature strangulation",
                "Manual throttling",
                "Bansdola"
            ),
            correctIndex = 0,
            explanation = "Hanging produces an oblique, incomplete ligature mark situated above the thyroid cartilage pointing toward the suspension knot, whereas ligature strangulation produces a horizontal, complete mark at or below the thyroid cartilage.",
            highYieldPearl = "Dribble marks of saliva from the angle of mouth opposite the knot are classic antemortem signs of hanging."
        ),
        NeetPgQuestion(
            id = "pg_fmt_02",
            subjectName = "Forensic Medicine",
            topicTag = "Clinical Toxicology",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = true,
            stem = "A farmer is brought to casualty with pinpoint pupils, profuse bronchorrhea, fasciculations, and garlic-like breath odor. After stabilizing airway/breathing, what drug should be administered immediately in escalating doses until tracheobronchial secretions clear?",
            options = listOf(
                "Atropine IV",
                "Pralidoxime alone without Atropine",
                "Naloxone IV",
                "Flumazenil IV"
            ),
            correctIndex = 0,
            explanation = "Organophosphate poisoning inhibits acetylcholinesterase, causing a cholinergic crisis (DUMBBELLS). Immediate IV Atropine reverses muscarinic bronchorrhea and bradycardia; Pralidoxime (2-PAM) is added to reactivate enzyme before aging occurs.",
            highYieldPearl = "Endpoint of atropinization: Clear lung fields (absence of crepitations), dry axillae, HR > 80 bpm — NOT pupil dilatation alone."
        ),
        NeetPgQuestion(
            id = "pg_med_01",
            subjectName = "Medicine",
            topicTag = "Cardiology & ACS",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "A 56-year-old diabetic man arrives 90 minutes after crushing retrosternal chest pain. ECG reveals 4 mm ST-segment elevation in leads II, III, and aVF with ST depression in I and aVL, plus hypotension (BP 84/56 mmHg) and clear lung fields with raised JVP. Which drug must be avoided?",
            options = listOf(
                "Sublingual Nitroglycerin",
                "Aspirin 325 mg chewed",
                "Isotonic Normal Saline bolus",
                "Primary PCI"
            ),
            correctIndex = 0,
            explanation = "Inferior wall MI with hypotension, raised JVP, and clear lungs indicates Right Ventricular Infarction (confirm with right-sided lead V4R). RV infarction is preload-dependent; venodilators like Nitroglycerin drop preload and precipitate severe shock.",
            highYieldPearl = "Suspect RVMI in every inferior wall STEMI; give cautious IV fluid boluses and avoid nitrates/morphine."
        ),
        NeetPgQuestion(
            id = "pg_med_02",
            subjectName = "Medicine",
            topicTag = "Acid-Base & Electrolytes",
            isPyq = true,
            pyqExamTag = "INI-CET 2023",
            isClinicalVignette = true,
            stem = "A patient with CKD misses dialysis and has serum K+ 7.4 mEq/L with peaked T waves and widened QRS complexes on ECG. Which agent stabilizes the myocardial cell membrane within 1–3 minutes?",
            options = listOf(
                "IV Calcium Gluconate 10%",
                "Insulin + Dextrose IV",
                "Nebulized Salbutamol",
                "Sodium Polystyrene Sulfonate"
            ),
            correctIndex = 0,
            explanation = "IV Calcium Gluconate raises the cardiac threshold potential immediately (within 1–3 minutes) to prevent ventricular fibrillation, though it does not lower serum potassium. Insulin-dextrose shifts K+ intracellularly over 15–30 minutes.",
            highYieldPearl = "Calcium Gluconate is cardioprotective; Insulin+Glucose & Salbutamol redistribute K+; Dialysis/binders remove K+."
        ),
        NeetPgQuestion(
            id = "pg_surg_01",
            subjectName = "Surgery",
            topicTag = "Trauma & ATLS",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "Following blunt thoracic trauma, a 30-year-old man has BP 78/48 mmHg, HR 132/min, tracheal deviation to the left, absent breath sounds on the right, and hyperresonance on percussion. What is the immediate next step?",
            options = listOf(
                "Immediate needle/finger thoracostomy decompression on the right chest",
                "Urgent upright Chest X-ray",
                "Contrast CT thorax",
                "Pericardiocentesis"
            ),
            correctIndex = 0,
            explanation = "Tension pneumothorax is a clinical diagnosis requiring immediate decompression (finger thoracostomy or wide-bore needle in 4th/5th ICS anterior-to-midaxillary line in adults) followed by tube thoracostomy. Never delay for X-ray!",
            highYieldPearl = "Both tension pneumothorax and cardiac tamponade have hypotension + raised JVP; hyperresonance & absent breath sounds distinguish tension pneumothorax."
        ),
        NeetPgQuestion(
            id = "pg_surg_02",
            subjectName = "Surgery",
            topicTag = "Thyroid & Parathyroid",
            isPyq = false,
            pyqExamTag = "High-Yield Clinical",
            isClinicalVignette = true,
            stem = "Twelve hours after total thyroidectomy, a patient develops tingling around the lips, carpopedal spasm on inflating a BP cuff (Trousseau sign), and neck tightness is absent. What is the most likely etiology?",
            options = listOf(
                "Transient hypoparathyroidism (hypocalcemia)",
                "Bilateral recurrent laryngeal nerve injury",
                "Tension hematoma in neck",
                "Thyroid storm"
            ),
            correctIndex = 0,
            explanation = "Devascularization or inadvertent removal of parathyroid glands after total thyroidectomy causes hypocalcemia (Chvostek and Trousseau signs) typically 12–48 hours post-op.",
            highYieldPearl = "Expanding neck hematoma with stridor requires immediate bedside suture removal and evacuation."
        ),
        NeetPgQuestion(
            id = "pg_path_01",
            subjectName = "Pathology",
            topicTag = "Hematology & Leukemia",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = true,
            stem = "A 34-year-old patient presents with gingival bleeding, epistaxis, and ecchymoses. Peripheral smear shows blasts packed with bundles of Auer rods (faggot cells). Which chromosomal translocation and targeted treatment apply?",
            options = listOf(
                "t(15;17) PML-RARA • All-trans retinoic acid (ATRA)",
                "t(9;22) BCR-ABL • Imatinib",
                "t(8;14) c-MYC • Cyclophosphamide",
                "t(14;18) BCL-2 • Rituximab"
            ),
            correctIndex = 0,
            explanation = "Acute Promyelocytic Leukemia (AML-M3) features t(15;17) generating the PML-RARA fusion protein, high risk of DIC, faggot cells (multiple Auer rods), and exquisite sensitivity to ATRA + Arsenic Trioxide.",
            highYieldPearl = "Start ATRA immediately upon morphological suspicion to prevent fatal DIC hemorrhage."
        ),
        NeetPgQuestion(
            id = "pg_path_02",
            subjectName = "Pathology",
            topicTag = "Renal Pathology",
            isPyq = true,
            pyqExamTag = "INI-CET 2023",
            isClinicalVignette = true,
            stem = "An 8-year-old boy presents 2 weeks after impetigo with periorbital puffiness, smoky brown urine, and hypertension. Electron microscopy of kidney biopsy is most likely to show:",
            options = listOf(
                "Subepithelial electron-dense humps",
                "Effacement of podocyte foot processes alone",
                "Linear IgG immunofluorescence along GBM",
                "Wire-loop capillaries"
            ),
            correctIndex = 0,
            explanation = "Post-streptococcal glomerulonephritis (PSGN) presents 1–3 weeks post-pharyngitis/impetigo with nephritic syndrome, low C3, granular 'starry-sky' IF, and classic subepithelial humps on EM.",
            highYieldPearl = "Diffuse effacement of foot processes without immune deposits = Minimal Change Disease."
        ),
        NeetPgQuestion(
            id = "pg_phar_01",
            subjectName = "Pharmacology",
            topicTag = "Antimicrobials & Adverse Effects",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "A patient on multi-drug anti-tubercular therapy (ATT) develops difficulty distinguishing red and green colors and decreased visual acuity. Which drug should be stopped immediately?",
            options = listOf(
                "Ethambutol",
                "Isoniazid",
                "Rifampicin",
                "Pyrazinamide"
            ),
            correctIndex = 0,
            explanation = "Ethambutol causes dose-dependent retrobulbar optic neuritis presenting early as red-green dyschromatopsia and central scotoma; stop Ethambutol immediately to prevent permanent blindness.",
            highYieldPearl = "Isoniazid peripheral neuropathy is prevented by Pyridoxine (Vitamin B6); Pyrazinamide causes hyperuricemia."
        ),
        NeetPgQuestion(
            id = "pg_phar_02",
            subjectName = "Pharmacology",
            topicTag = "Autonomic Pharmacology",
            isPyq = true,
            pyqExamTag = "NEET-PG 2022",
            isClinicalVignette = false,
            stem = "Which beta-blocker also has intrinsic alpha-1 adrenergic blocking activity, making it useful in hypertensive emergencies and pregnancy-induced hypertension?",
            options = listOf(
                "Labetalol",
                "Atenolol",
                "Propranolol",
                "Esmolol"
            ),
            correctIndex = 0,
            explanation = "Labetalol (and Carvedilol) blocks both beta-1/beta-2 and alpha-1 receptors, reducing peripheral vascular resistance without reflex tachycardia; IV Labetalol is first-line in severe preeclampsia.",
            highYieldPearl = "Avoid non-selective beta-blockers alone in pheochromocytoma crisis due to unopposed alpha-mediated vasoconstriction."
        ),
        NeetPgQuestion(
            id = "pg_micro_01",
            subjectName = "Microbiology",
            topicTag = "Bacteriology & Toxins",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = true,
            stem = "A child presents with fever, sore throat, bull-neck lymphadenopathy, and an adherent greyish pseudomembrane over the tonsils that bleeds on scraping. How does the causative toxin inhibit host cells?",
            options = listOf(
                "ADP-ribosylation of Elongation Factor-2 (EF-2)",
                "Cleavage of 60S ribosomal subunit rRNA",
                "Activation of adenylate cyclase via Gs protein",
                "Inhibition of GABA/glycine release"
            ),
            correctIndex = 0,
            explanation = "Corynebacterium diphtheriae exotoxin (and Pseudomonas exotoxin A) inactivates EF-2 via ADP-ribosylation, halting host protein synthesis and producing myocarditis/neuropathy.",
            highYieldPearl = "Diagnosis: Albert stain (metachromatic Babes-Ernst granules), Loffler serum slope, Potassium tellurite agar."
        ),
        NeetPgQuestion(
            id = "pg_obg_01",
            subjectName = "OBG",
            topicTag = "Hypertensive Disorders in Pregnancy",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "A 32-week primigravida with BP 166/112 mmHg and 3+ proteinuria develops a generalized tonic-clonic seizure. What is the drug of choice for controlling and preventing further eclamptic fits, and what is the antidote for its toxicity?",
            options = listOf(
                "Magnesium Sulfate (Pritchard regimen); Antidote: IV Calcium Gluconate",
                "IV Phenytoin; Antidote: Flumazenil",
                "IV Diazepam; Antidote: Naloxone",
                "IV Labetalol; Antidote: Glucagon"
            ),
            correctIndex = 0,
            explanation = "Magnesium sulfate (MgSO4) is the gold-standard anticonvulsant in eclampsia (4 g IV + 10 g IM loading). Monitor knee jerk reflex, respiratory rate (>=16/min), and urine output (>=30 mL/hr); toxicity is reversed with 10% Calcium Gluconate.",
            highYieldPearl = "Loss of deep tendon (patellar) reflexes is the earliest clinical sign of MgSO4 toxicity (at 7–10 mEq/L)."
        ),
        NeetPgQuestion(
            id = "pg_paed_01",
            subjectName = "Paediatrics",
            topicTag = "Neonatology & Resuscitation",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = true,
            stem = "A term newborn has HR 72/min and gasping respirations at 60 seconds despite drying, warming, and tactile stimulation. What is the next immediate step in neonatal resuscitation?",
            options = listOf(
                "Positive Pressure Ventilation (PPV) with room air (21% O2)",
                "Chest compressions immediately",
                "IV Epinephrine via umbilical vein",
                "Endotracheal suctioning first"
            ),
            correctIndex = 0,
            explanation = "Per NRP guidelines, if HR < 100/min or apneic/gasping after initial steps, initiate PPV within the 'Golden Minute' using 21% O2 in term neonates (>=35 weeks). Chest compressions begin only if HR remains < 60/min despite 30s of effective PPV.",
            highYieldPearl = "Rate of PPV alone: 40–60 breaths/min; 3:1 compression-to-ventilation ratio when HR < 60/min."
        ),
        NeetPgQuestion(
            id = "pg_anat_01",
            subjectName = "Anatomy",
            topicTag = "Neuroanatomy & Skull Base",
            isPyq = true,
            pyqExamTag = "INI-CET 2024",
            isClinicalVignette = true,
            stem = "A patient with cavernous sinus thrombosis develops an inability to abduct the affected eye before other ocular motor nerves are paralyzed. Why is this nerve affected earliest?",
            options = listOf(
                "CN VI lies free within the sinus cavity alongside the internal carotid artery",
                "CN VI runs in the lateral wall closest to the sphenoid sinus",
                "CN VI has no dural sheath",
                "CN VI exits through the optic canal"
            ),
            correctIndex = 0,
            explanation = "In the cavernous sinus, CN III, IV, V1, and V2 travel within the fibrous lateral dural wall, whereas CN VI (Abducens) runs medially right through the venous lumen inferolateral to the ICA.",
            highYieldPearl = "Dangerous area of face drains via facial -> angular -> superior ophthalmic vein into cavernous sinus."
        ),
        NeetPgQuestion(
            id = "pg_phys_01",
            subjectName = "Physiology",
            topicTag = "Cardiovascular Physiology",
            isPyq = true,
            pyqExamTag = "NEET-PG 2023",
            isClinicalVignette = false,
            stem = "During the cardiac cycle, which phase corresponds to the closure of the mitral and tricuspid valves (S1) through the opening of the aortic and pulmonary valves?",
            options = listOf(
                "Isovolumetric ventricular contraction",
                "Rapid ventricular ejection",
                "Isovolumetric relaxation",
                "Protodiastole"
            ),
            correctIndex = 0,
            explanation = "Isovolumetric contraction starts with AV valve closure (S1) and ends when ventricular pressure exceeds aortic/pulmonary diastolic pressure to open semilunar valves; all 4 valves are closed and volume remains constant.",
            highYieldPearl = "S1 = AV closure (Mitral before Tricuspid); S2 = Semilunar closure (A2 before P2)."
        ),
        NeetPgQuestion(
            id = "pg_med_03",
            subjectName = "Medicine",
            topicTag = "Neurology & Stroke",
            isPyq = true,
            pyqExamTag = "NEET-PG 2024",
            isClinicalVignette = true,
            stem = "A 66-year-old hypertensive man develops sudden left hemiparesis 75 minutes ago. What is the single most critical first investigation before considering IV Alteplase thrombolysis?",
            options = listOf(
                "Non-contrast CT Head (NCCT)",
                "MRI Brain with contrast",
                "Carotid Doppler ultrasound",
                "Lumbar puncture"
            ),
            correctIndex = 0,
            explanation = "Non-contrast CT Head must be performed stat (door-to-CT < 20 min) to rule out intracranial hemorrhage before administering IV r-tPA (Alteplase/Tenecteplase) within the 4.5-hour window.",
            highYieldPearl = "BP must be < 185/110 mmHg before initiating IV thrombolysis."
        )
    )

    val allSubjects: List<String>
        get() = listOf("All Subjects") + questions.map { it.subjectName }.distinct().sorted()
}
