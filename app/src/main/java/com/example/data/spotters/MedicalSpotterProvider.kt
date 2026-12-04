package com.example.data.spotters

enum class SpotterPlateType {
    ECG_ANTERIOR_STEMI,
    ECG_ATRIAL_FIBRILLATION,
    CXR_TENSION_PNEUMOTHORAX,
    CT_EXTRADURAL_HEMATOMA,
    CT_SUBDURAL_HEMATOMA,
    OPHTHAL_KF_RING,
    OPHTHAL_CHERRY_RED_SPOT,
    ENT_ACUTE_OTITIS_MEDIA,
    PATH_AUER_RODS,
    PATH_REED_STERNBERG
}

data class MedicalSpotterItem(
    val id: String,
    val title: String,
    val category: String,
    val subjectName: String,
    val plateType: SpotterPlateType,
    val visualClues: List<String>,
    val options: List<String>,
    val correctIndex: Int,
    val diagnosticExplanation: String,
    val highYieldPearl: String
)

object MedicalSpotterProvider {

    val spotters: List<MedicalSpotterItem> = listOf(
        MedicalSpotterItem(
            id = "spot_ecg_stemi",
            title = "Anterior Wall Myocardial Infarction (ECG)",
            category = "ECG",
            subjectName = "Medicine",
            plateType = SpotterPlateType.ECG_ANTERIOR_STEMI,
            visualClues = listOf(
                "Convex upwards ('tombstone') ST-segment elevation >2 mm",
                "Pathological Q waves emerging in precordial leads V1–V4",
                "Reciprocal ST-segment depression in inferior leads"
            ),
            options = listOf(
                "Acute Anterior Wall STEMI (LAD occlusion)",
                "Acute Pericarditis (diffuse concave ST elevation)",
                "Hyperkalemia (sine-wave pattern)",
                "Wolff-Parkinson-White (delta wave)"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Localized convex ('tombstone') ST elevation in V1–V4 with reciprocal depression in inferior leads confirms Acute Anterior STEMI from LAD occlusion.",
            highYieldPearl = "Pericarditis shows diffuse concave-upward ST elevation across almost all leads with PR depression and NO reciprocal ST depression (except aVR)."
        ),
        MedicalSpotterItem(
            id = "spot_ecg_afib",
            title = "Irregularly Irregular Narrow-Complex Rhythm",
            category = "ECG",
            subjectName = "Medicine",
            plateType = SpotterPlateType.ECG_ATRIAL_FIBRILLATION,
            visualClues = listOf(
                "Absent distinct P waves; undulating fibrillatory baseline (f waves)",
                "Irregularly irregular R–R intervals",
                "Narrow QRS complexes"
            ),
            options = listOf(
                "Atrial Fibrillation",
                "Atrial Flutter with fixed 2:1 block",
                "Sinus Bradycardia",
                "Complete Heart Block (3rd degree)"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Irregularly irregular R–R intervals paired with absent P waves and chaotic fibrillatory baseline is pathognomonic for Atrial Fibrillation.",
            highYieldPearl = "Evaluate thromboembolic stroke risk with CHA2DS2-VASc score; Mitral Stenosis + AF requires Warfarin (not DOACs)."
        ),
        MedicalSpotterItem(
            id = "spot_cxr_ptx",
            title = "Unilateral Hyperlucent Hemithorax & Shift",
            category = "Radiology",
            subjectName = "Surgery",
            plateType = SpotterPlateType.CXR_TENSION_PNEUMOTHORAX,
            visualClues = listOf(
                "Jet-black right hemithorax devoid of peripheral lung markings",
                "Visible collapsed lung margin medially near the hilum",
                "Mediastinal and tracheal shift to the opposite (left) side & flattened right diaphragm"
            ),
            options = listOf(
                "Right-sided Tension Pneumothorax",
                "Right-sided Massive Pleural Effusion",
                "Right Upper Lobe Collapse",
                "Congenital Diaphragmatic Hernia"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Pleural air under positive pressure collapses the ipsilateral lung and pushes the trachea, heart, and diaphragm away from the affected hemithorax.",
            highYieldPearl = "Collapse pulls the trachea TOWARD the lesion; Tension pneumothorax and large effusion push it AWAY."
        ),
        MedicalSpotterItem(
            id = "spot_ct_edh",
            title = "Biconvex Hyperdense Cranial Collection",
            category = "CT Brain",
            subjectName = "Surgery",
            plateType = SpotterPlateType.CT_EXTRADURAL_HEMATOMA,
            visualClues = listOf(
                "Biconvex / lentiform (lens-shaped) bright white hyperdensity",
                "Strictly limited by cranial suture lines",
                "Classic association with temporal bone pterion fracture"
            ),
            options = listOf(
                "Acute Extradural (Epidural) Hematoma",
                "Acute Subdural Hematoma",
                "Subarachnoid Hemorrhage (star sign)",
                "Ischemic MCA Infarct"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Extradural hematomas dissect between periosteal dura and skull, stopped by tight dural attachments at cranial sutures -> biconvex lens shape.",
            highYieldPearl = "Middle meningeal artery laceration at the pterion + Lucid interval = Classic Extradural Hematoma."
        ),
        MedicalSpotterItem(
            id = "spot_ct_sdh",
            title = "Crescentic Extra-Axial Collection",
            category = "CT Brain",
            subjectName = "Forensic Medicine",
            plateType = SpotterPlateType.CT_SUBDURAL_HEMATOMA,
            visualClues = listOf(
                "Concave-convex (crescent/banana-shaped) extra-axial hyperdensity",
                "Crosses cranial suture lines freely; stops at falx/tentorium",
                "Sulcal effacement and midline shift"
            ),
            options = listOf(
                "Acute Subdural Hematoma (bridging vein tear)",
                "Acute Extradural Hematoma",
                "Brain Abscess (ring-enhancing)",
                "Hydrocephalus"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Tearing of cortical bridging veins in the potential subdural space spreads freely over the cerebral hemisphere, crossing suture lines in a crescent configuration.",
            highYieldPearl = "Common in elderly patients, alcoholics, and shaken-baby trauma even after minor head bumps."
        ),
        MedicalSpotterItem(
            id = "spot_oph_kf",
            title = "Golden-Brown Corneal Peripheral Ring",
            category = "Ophthalmology",
            subjectName = "Ophthalmology",
            plateType = SpotterPlateType.OPHTHAL_KF_RING,
            visualClues = listOf(
                "Golden-brown / greenish-brown copper deposit ring at corneal limbus",
                "Located in Descemet's membrane, starts superiorly then inferiorly",
                "Associated with sunflower cataract and neuropsychiatric signs"
            ),
            options = listOf(
                "Kayser-Fleischer Ring (Wilson's Disease)",
                "Arcus Senilis (Hyperlipidemia)",
                "Bitot's Spot (Vitamin A deficiency)",
                "Vossius Ring (Blunt trauma)"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Copper deposition in Descemet's membrane (ATP7B mutation on chromosome 13) creates the Kayser-Fleischer ring seen on slit-lamp exam.",
            highYieldPearl = "Low serum ceruloplasmin + high 24h urinary copper + D-penicillamine/Trientine treatment."
        ),
        MedicalSpotterItem(
            id = "spot_oph_crao",
            title = "Pale Macula with Bright Foveal Spot",
            category = "Ophthalmology",
            subjectName = "Ophthalmology",
            plateType = SpotterPlateType.OPHTHAL_CHERRY_RED_SPOT,
            visualClues = listOf(
                "Milky pale ischemic retina throughout posterior pole",
                "Contrasting bright red central fovea ('Cherry-red spot')",
                "Narrowed 'box-carring' retinal arterioles"
            ),
            options = listOf(
                "Central Retinal Artery Occlusion (CRAO)",
                "Central Retinal Vein Occlusion (Blood & Thunder fundus)",
                "Retinal Detachment",
                "Hypertensive Papilledema"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Ischemic inner retinal layers turn opaque white, while the thin foveola (nourished by underlying choroidal circulation) retains its bright red glow.",
            highYieldPearl = "Ocular emergency: Ocular massage, anterior chamber paracentesis, IV Acetazolamide; also seen in Tay-Sachs & Niemann-Pick disease."
        ),
        MedicalSpotterItem(
            id = "spot_ent_aom",
            title = "Congested Bulging Tympanic Membrane",
            category = "ENT",
            subjectName = "ENT",
            plateType = SpotterPlateType.ENT_ACUTE_OTITIS_MEDIA,
            visualClues = listOf(
                "Diffuse hyperemia (flaming red appearance) of tympanic membrane",
                "Bulging pars tensa obscuring the handle of malleus",
                "Loss of normal triangular cone of light"
            ),
            options = listOf(
                "Acute Suppurative Otitis Media (Stage of Suppuration)",
                "Serous Otitis Media (Glue ear with air-fluid meniscus)",
                "Otosclerosis (Schwartze flamingo-pink sign)",
                "Attic Cholesteatoma"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Pus under pressure in the middle ear stretches the tympanic membrane laterally, causing erythema, severe otalgia, bulging, and absent cone of light.",
            highYieldPearl = "MCC in children: Streptococcus pneumoniae > H. influenzae; Myringotomy is done in the postero-inferior quadrant."
        ),
        MedicalSpotterItem(
            id = "spot_path_auer",
            title = "Needle-Like Intracytoplasmic Inclusions in Blasts",
            category = "Pathology",
            subjectName = "Pathology",
            plateType = SpotterPlateType.PATH_AUER_RODS,
            visualClues = listOf(
                "Large myeloblasts with fine lacy chromatin and 2–4 nucleoli",
                "Azurophilic crystalline rod inclusions (Auer rods)",
                "Sudan Black B & Myeloperoxidase (MPO) positive"
            ),
            options = listOf(
                "Acute Myeloid Leukemia (AML)",
                "Acute Lymphoblastic Leukemia (ALL)",
                "Chronic Lymphocytic Leukemia (Smudge cells)",
                "Infectious Mononucleosis (Downey cells)"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Auer rods are fused primary azurophilic granules diagnostic of myeloid lineage (AML), especially prominent in AML-M3 (faggot cells).",
            highYieldPearl = "Smudge cells = CLL; Heinz bodies = G6PD deficiency; Howell-Jolly bodies = Asplenia."
        ),
        MedicalSpotterItem(
            id = "spot_path_rs",
            title = "Large Binucleated 'Owl-Eye' Lymphoid Cell",
            category = "Pathology",
            subjectName = "Pathology",
            plateType = SpotterPlateType.PATH_REED_STERNBERG,
            visualClues = listOf(
                "Giant mirror-image binucleated cell",
                "Prominent eosinophilic inclusion-like nucleoli with perinuclear halo",
                "CD15 and CD30 positive immunophenotype"
            ),
            options = listOf(
                "Hodgkin Lymphoma (Classic Reed-Sternberg Cell)",
                "Burkitt Lymphoma (Starry-sky macrophages)",
                "Multiple Myeloma (Russell bodies)",
                "Hairy Cell Leukemia (TRAP positive)"
            ),
            correctIndex = 0,
            diagnosticExplanation = "Classic binucleated 'owl-eye' Reed-Sternberg cells (CD15+, CD30+, PAX5+) in an inflammatory background define Classical Hodgkin Lymphoma.",
            highYieldPearl = "Nodular sclerosis is the MC subtype overall (lacunar RS cells); Lymphocyte-predominant has best prognosis ('Popcorn' CD20+ cells)."
        )
    )
}
