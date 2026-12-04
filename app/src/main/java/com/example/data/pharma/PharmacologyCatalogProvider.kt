package com.example.data.pharma

data class DrugProfile(
    val id: String,
    val name: String,
    val drugClass: String,
    val system: String,
    val moa: String,
    val clinicalUses: String,
    val adverseEffects: String,
    val contraindications: String,
    val antidoteOrPearl: String,
    val rapidRecallPrompt: String,
    val rapidRecallAnswer: String
)

object PharmacologyCatalogProvider {

    val drugs: List<DrugProfile> = listOf(
        DrugProfile(
            id = "drug_atropine",
            name = "Atropine",
            drugClass = "Muscarinic Antagonist",
            system = "ANS",
            moa = "Competitive reversible antagonist at M1–M5 muscarinic acetylcholine receptors.",
            clinicalUses = "Organophosphate poisoning, symptomatic sinus bradycardia, preanesthetic antisialagogue, iridocyclitis mydriatic.",
            adverseEffects = "Dry mouth, blurred vision, photophobia, urinary retention, flushing, hyperthermia, delirium.",
            contraindications = "Narrow-angle glaucoma, obstructive uropathy/BPH, paralytic ileus.",
            antidoteOrPearl = "Physostigmine (crosses BBB) reverses central + peripheral anticholinergic toxicity.",
            rapidRecallPrompt = "What is the endpoint of atropinization in Organophosphate poisoning?",
            rapidRecallAnswer = "Clear lungs (cessation of bronchorrhea), dry axillae, and HR > 80/min."
        ),
        DrugProfile(
            id = "drug_pralidoxime",
            name = "Pralidoxime (2-PAM)",
            drugClass = "Cholinesterase Reactivator",
            system = "ANS",
            moa = "Cleaves the phosphorylated bond from acetylcholinesterase before 'aging' occurs, regenerating active enzyme.",
            clinicalUses = "Organophosphate poisoning (always combined with Atropine).",
            adverseEffects = "Dizziness, blurred vision, transient hypertension/laryngospasm on rapid IV push.",
            contraindications = "Carbaryl (carbamate) poisoning (may worsen toxicity).",
            antidoteOrPearl = "Ineffective once the OP-enzyme complex undergoes irreversible 'aging' (e.g. Soman).",
            rapidRecallPrompt = "Which poison reverses poorly with 2-PAM and relies on Atropine alone?",
            rapidRecallAnswer = "Carbamate insecticides (reversible AChE inhibitors like carbaryl)."
        ),
        DrugProfile(
            id = "drug_digoxin",
            name = "Digoxin",
            drugClass = "Cardiac Glycoside",
            system = "Cardiovascular",
            moa = "Inhibits Na+/K+-ATPase -> increases intracellular Na+ -> reduces Ca2+ extrusion via NCX -> positive inotropy; also increases vagal tone.",
            clinicalUses = "HFrEF symptom control, rate control in Atrial Fibrillation.",
            adverseEffects = "Nausea, xanthopsia (yellow-green vision), bidirectional ventricular tachycardia, PAT with block.",
            contraindications = "WPW syndrome with AF, HOCM, significant AV block, hypokalemia (precipitates toxicity).",
            antidoteOrPearl = "Digibind (Digoxin immune Fab) + correct hypokalemia/hypomagnesemia.",
            rapidRecallPrompt = "Which electrolyte abnormality most strongly predisposes to Digoxin toxicity?",
            rapidRecallAnswer = "Hypokalemia (K+ competes with Digoxin at the Na+/K+-ATPase binding site)."
        ),
        DrugProfile(
            id = "drug_labetalol",
            name = "Labetalol",
            drugClass = "Combined Alpha + Beta Blocker",
            system = "Cardiovascular",
            moa = "Competitive antagonist of beta-1, beta-2, and alpha-1 adrenergic receptors (beta:alpha ~ 3:1 oral, 7:1 IV).",
            clinicalUses = "Severe preeclampsia/eclampsia BP control, aortic dissection, hypertensive emergencies.",
            adverseEffects = "Postural hypotension, scalp tingling, bronchospasm in asthmatics.",
            contraindications = "Bronchial asthma, decompensated heart failure, 2nd/3rd-degree heart block.",
            antidoteOrPearl = "IV Glucagon reverses severe refractory beta-blocker bradycardia/hypotension.",
            rapidRecallPrompt = "First-line IV antihypertensive in severe pregnancy hypertension?",
            rapidRecallAnswer = "IV Labetalol (or IV Hydralazine / oral Nifedipine)."
        ),
        DrugProfile(
            id = "drug_amiodarone",
            name = "Amiodarone",
            drugClass = "Class III Antiarrhythmic",
            system = "Cardiovascular",
            moa = "Blocks K+ channels (prolongs action potential & ERP), plus Na+, Ca2+, and beta-blocking actions.",
            clinicalUses = "Pulseless VT/VF arrest, recurrent VT, AF rhythm control in structural heart disease.",
            adverseEffects = "Pulmonary fibrosis (most serious), hypo/hyperthyroidism, corneal microdeposits, blue-grey skin, hepatotoxicity.",
            contraindications = "Iodine hypersensitivity, severe sinus node dysfunction without pacemaker.",
            antidoteOrPearl = "Extremely long t1/2 (~25–100 days); low risk of Torsades despite QT prolongation.",
            rapidRecallPrompt = "Which organ toxicity is the most fatal adverse effect of chronic Amiodarone?",
            rapidRecallAnswer = "Interstitial pulmonary fibrosis (monitor PFTs & CXR)."
        ),
        DrugProfile(
            id = "drug_isoniazid",
            name = "Isoniazid (INH)",
            drugClass = "First-Line Antitubercular",
            system = "Antimicrobials",
            moa = "Prodrug activated by bacterial KatG catalase-peroxidase -> inhibits mycolic acid cell wall synthesis (InhA).",
            clinicalUses = "Active TB (HRZE) and Latent TB monotherapy/3HP.",
            adverseEffects = "Hepatitis, peripheral neuropathy (Vitamin B6 depletion), drug-induced lupus, sideroblastic anemia.",
            contraindications = "Active severe drug-induced hepatitis.",
            antidoteOrPearl = "IV Pyridoxine (Vitamin B6) gram-for-gram reverses INH overdose refractory seizures.",
            rapidRecallPrompt = "Slow acetylators on Isoniazid are at higher risk of which autoimmune side effect?",
            rapidRecallAnswer = "Drug-induced Lupus (anti-histone antibodies positive) and peripheral neuropathy."
        ),
        DrugProfile(
            id = "drug_rifampicin",
            name = "Rifampicin",
            drugClass = "Rifamycin Antitubercular",
            system = "Antimicrobials",
            moa = "Inhibits bacterial DNA-dependent RNA polymerase (rpoB subunit).",
            clinicalUses = "TB, Leprosy, meningococcal & Hib chemoprophylaxis, MRSA prosthetic joint biofilm.",
            adverseEffects = "Orange-red urine/tears/sweat, hepatotoxicity, flu-like syndrome, potent CYP450 induction.",
            contraindications = "Concomitant protease inhibitors / nevirapine without adjustment.",
            antidoteOrPearl = "Potent CYP450 inducer -> causes OCP failure, warfarin resistance, and reduced tacrolimus levels.",
            rapidRecallPrompt = "Mechanism of resistance to Rifampicin in Mycobacterium tuberculosis?",
            rapidRecallAnswer = "Point mutation in the rpoB gene (detected rapidly by CBNAAT/GeneXpert)."
        ),
        DrugProfile(
            id = "drug_vancomycin",
            name = "Vancomycin",
            drugClass = "Glycopeptide Antibiotic",
            system = "Antimicrobials",
            moa = "Binds D-Ala-D-Ala terminus of peptidoglycan precursor, blocking transglycosylation & cross-linking.",
            clinicalUses = "MRSA bacteremia/endocarditis/meningitis, oral Vancomycin for C. difficile colitis.",
            adverseEffects = "Red Man syndrome (histamine flush on rapid infusion), nephrotoxicity, ototoxicity.",
            contraindications = "Previous severe anaphylaxis; adjust dose in renal impairment (monitor troughs/AUC).",
            antidoteOrPearl = "VRE resistance arises via replacement of D-Ala-D-Ala with D-Ala-D-Lactate (vanA gene).",
            rapidRecallPrompt = "How is Vancomycin-induced Red Man syndrome prevented?",
            rapidRecallAnswer = "Slow IV infusion over >= 60–90 minutes and antihistamine premedication."
        ),
        DrugProfile(
            id = "drug_lithium",
            name = "Lithium",
            drugClass = "Mood Stabilizer",
            system = "CNS",
            moa = "Inhibits inositol monophosphatase & GSK-3beta, stabilizing bipolar neuronal excitability.",
            clinicalUses = "Acute mania & maintenance prophylaxis in Bipolar Disorder (reduces suicide risk).",
            adverseEffects = "Fine tremor, nephrogenic diabetes insipidus, hypothyroidism, leukocytosis, Ebstein anomaly in 1st trimester.",
            contraindications = "Severe renal failure, hyponatremia, first-trimester pregnancy (if avoidable).",
            antidoteOrPearl = "Thiazides, NSAIDs, and ACE inhibitors reduce renal clearance and precipitate toxicity (hemolysis/dialysis if >2.5–4 mEq/L).",
            rapidRecallPrompt = "Therapeutic plasma range for chronic Lithium maintenance?",
            rapidRecallAnswer = "0.6–1.2 mEq/L (narrow therapeutic index; >1.5 causes ataxia, coarse tremor, seizures)."
        ),
        DrugProfile(
            id = "drug_valproate",
            name = "Sodium Valproate",
            drugClass = "Broad-Spectrum Antiepileptic",
            system = "CNS",
            moa = "Blocks voltage-gated Na+ channels, T-type Ca2+ channels, and inhibits GABA transaminase.",
            clinicalUses = "Generalized tonic-clonic, absence, myoclonic (JME) seizures, bipolar mania, migraine prophylaxis.",
            adverseEffects = "Hepatotoxicity, acute pancreatitis, weight gain, PCOS, neural tube defects (spina bifida).",
            contraindications = "Pregnancy (women of childbearing age unless no alternative), urea cycle disorders, mitochondrial POLG disease.",
            antidoteOrPearl = "Oral/IV L-Carnitine treats hyperammonemic encephalopathy / acute Valproate overdose.",
            rapidRecallPrompt = "Drug of choice for Juvenile Myoclonic Epilepsy (JME) in males?",
            rapidRecallAnswer = "Sodium Valproate (Levetiracetam/Lamotrigine preferred in females of reproductive age)."
        ),
        DrugProfile(
            id = "drug_metformin",
            name = "Metformin",
            drugClass = "Biguanide",
            system = "Endocrine",
            moa = "Activates AMPK -> suppresses hepatic gluconeogenesis and enhances peripheral insulin sensitivity.",
            clinicalUses = "First-line Type 2 Diabetes Mellitus, PCOS, gestational diabetes.",
            adverseEffects = "GI upset/diarrhea, Vitamin B12 deficiency (long-term), rare lactic acidosis.",
            contraindications = "eGFR < 30 mL/min/1.73 m2, severe hypoxia/shock, decompensated heart/liver failure.",
            antidoteOrPearl = "Weight neutral / modest weight loss and zero monotherapy hypoglycemia risk.",
            rapidRecallPrompt = "Which vitamin deficiency requires screening during chronic Metformin therapy?",
            rapidRecallAnswer = "Vitamin B12 deficiency (megaloblastic anemia / neuropathy)."
        ),
        DrugProfile(
            id = "drug_nac",
            name = "N-Acetylcysteine (NAC)",
            drugClass = "Antidote / Glutathione Donor",
            system = "Antidotes & Toxicology",
            moa = "Replenishes hepatic glutathione stores to detoxify NAPQI (paracetamol toxic metabolite) and acts as free radical scavenger.",
            clinicalUses = "Acetaminophen (Paracetamol) overdose (Rumack-Matthew nomogram), contrast nephropathy prevention adjunct.",
            adverseEffects = "Nausea/vomiting, anaphylactoid reactions with IV infusion.",
            contraindications = "True hypersensitivity (give slowly with antihistamine if life-saving).",
            antidoteOrPearl = "Most effective when started within 8 hours of paracetamol ingestion.",
            rapidRecallPrompt = "Which toxic metabolite causes centrilobular hepatic necrosis in Paracetamol overdose?",
            rapidRecallAnswer = "NAPQI (N-acetyl-p-benzoquinone imine)."
        ),
        DrugProfile(
            id = "drug_naloxone",
            name = "Naloxone",
            drugClass = "Pure Opioid Antagonist",
            system = "Antidotes & Toxicology",
            moa = "Competitive antagonist at mu, kappa, and delta opioid receptors.",
            clinicalUses = "Acute opioid overdose respiratory depression (pinpoint pupils, RR < 10/min).",
            adverseEffects = "Acute precipitated opioid withdrawal, pulmonary edema on excessive dosing.",
            contraindications = "None in life-threatening respiratory depression.",
            antidoteOrPearl = "Short half-life (~30–60 min) -> repeat doses or infusion required for long-acting opioids (methadone).",
            rapidRecallPrompt = "Why must a patient revived by Naloxone after Methadone overdose remain monitored?",
            rapidRecallAnswer = "Renarcotization occurs when Naloxone wears off before long-acting Methadone is cleared."
        ),
        DrugProfile(
            id = "drug_flumazenil",
            name = "Flumazenil",
            drugClass = "Benzodiazepine Antagonist",
            system = "Antidotes & Toxicology",
            moa = "Competitive antagonist at the benzodiazepine binding site on the GABA-A receptor complex.",
            clinicalUses = "Iatrogenic benzodiazepine oversedation (endoscopy/ICU reversal).",
            adverseEffects = "Refractory seizures in chronic benzodiazepine users or co-ingestion of TCAs.",
            contraindications = "Mixed TCA + benzodiazepine overdose or chronic benzodiazepine dependence.",
            antidoteOrPearl = "Check ECG QRS width (>100 ms indicates TCA toxicity) before ever giving Flumazenil.",
            rapidRecallPrompt = "What is the antidote of choice for Tricyclic Antidepressant (TCA) cardiotoxicity?",
            rapidRecallAnswer = "Intravenous Sodium Bicarbonate (narrows QRS and overcomes Na+ channel blockade)."
        )
    )

    val allSystems: List<String>
        get() = listOf("All") + drugs.map { it.system }.distinct()
}
