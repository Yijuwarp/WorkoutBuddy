package com.example.workoutbuddy.data.database

import com.example.workoutbuddy.data.difficultyFromImpactLevel
import com.example.workoutbuddy.data.inferEquipmentForExercise

object DatabaseInitializer {
    val WEIGHTLESS_LIFT_NAMES: Set<String> = setOf(
        "Pull-ups",
        "Chin-ups",
        "Inverted Row",
        "Push-ups",
        "Pike Push-ups",
        "Dips",
        "Bodyweight Squats",
        "Glute Bridge",
        "Ab Wheel Rollout",
        "Jumping Jacks",
        "High Knees",
        "Burpees",
        "Mountain Climbers",
        "Butt Kicks",
        "Skater Jumps",
        "Walking Lunges",
        "Reverse Lunge",
        "Standing Calf Raise",
        "Step-ups"
    )

    fun getSeedExercises(): List<ExerciseEntity> {
        return listOf(

            // ==================== PUSH ====================

            ExerciseEntity(
                name = "Barbell Bench Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest",
                calorieBurnRate = 0.35,
                description = "The king of chest exercises. Lie flat on a bench and press a barbell from chest to full extension. Targets pectorals, front deltoids, and triceps.",
                howToSteps = "Set up a barbell on the rack at arm's length height.\nLie flat on the bench, eyes under the bar.\nGrip the bar slightly wider than shoulder-width.\nUnrack the bar, lower it slowly to mid-chest.\nPress up explosively until arms are fully extended.\nRe-rack the bar after completing reps.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=vcBig73ojpE"
            ),
            ExerciseEntity(
                name = "Incline Barbell Bench Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Upper Chest",
                calorieBurnRate = 0.34,
                description = "Pressing a barbell on an inclined bench to emphasize the upper pectorals and front deltoids.",
                howToSteps = "Set bench to 30-45 degree incline.\nGrip barbell slightly wider than shoulder-width.\nUnrack and lower bar to upper chest.\nPress up in a slight arc back toward the rack.\nControl the descent, repeat.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=DbFgADa2PL8"
            ),
            ExerciseEntity(
                name = "Dumbbell Bench Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest",
                calorieBurnRate = 0.32,
                description = "Lie flat on a bench, pressing dumbbells upward for balanced chest growth with greater range of motion.",
                howToSteps = "Lie on bench with a dumbbell in each hand at chest level.\nPress both dumbbells directly upward until arms are extended.\nSlowly lower them back to chest level.\nKeep wrists straight throughout.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=QsYre__-aro"
            ),
            ExerciseEntity(
                name = "Incline Dumbbell Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Upper Chest",
                calorieBurnRate = 0.30,
                description = "Pressing dumbbells on an inclined bench to build the upper chest with balanced strength.",
                howToSteps = "Set bench to 30-45 degrees.\nSit with dumbbells on thighs, then lean back as you raise them to chest.\nPress up and slightly inward.\nLower with control back to starting position.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=8iPEnn-ltC8"
            ),
            ExerciseEntity(
                name = "Decline Barbell Bench Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Lower Chest",
                calorieBurnRate = 0.34,
                description = "Barbell press on a decline bench to emphasize the lower portion of the pectorals while still engaging triceps and front delts.",
                howToSteps = "Lie back on a decline bench and hook your feet under the pads.\nGrip the barbell slightly wider than shoulder-width and unrack it.\nLower the bar under control to your lower chest.\nPress back up explosively until arms are fully extended.\nRe-rack the bar after your final rep.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=LfyQBUKR8SE"
            ),
            ExerciseEntity(
                name = "Decline Dumbbell Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Lower Chest",
                calorieBurnRate = 0.32,
                description = "Decline-bench press with dumbbells for greater range of motion and unilateral control while targeting the lower chest.",
                howToSteps = "Lie back on a decline bench with a dumbbell in each hand, securing your feet under the pads.\nPress both dumbbells up above your lower chest until arms are extended.\nLower them under control to the sides of your chest.\nKeep your shoulders back and core braced throughout.\nPress back up, avoiding flaring your elbows out.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=k9CzXmJcJNw"
            ),
            ExerciseEntity(
                name = "Dumbbell Fly",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest",
                calorieBurnRate = 0.20,
                description = "Lying dumbbell fly that isolates the chest through a wide arc and deep stretch, building pec width.",
                howToSteps = "Lie flat on a bench holding a dumbbell in each hand above your chest.\nKeep a soft, fixed bend in your elbows throughout.\nLower the dumbbells out to the sides in a wide arc until you feel a chest stretch.\nSqueeze your chest to bring them back together over your chest.\nDon't let the dumbbells touch at the top to keep tension.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=L8MRBMGl7gc"
            ),
            ExerciseEntity(
                name = "Close-Grip Bench Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Triceps",
                calorieBurnRate = 0.30,
                description = "A bench press with a narrower grip and tucked elbows that shifts the emphasis onto the triceps for pressing strength.",
                howToSteps = "Lie on a flat bench and grip the bar slightly narrower than shoulder-width.\nUnrack and hold the bar over your chest.\nLower the bar to your lower chest, keeping elbows tucked close to your body.\nPress back up by extending the elbows, squeezing the triceps.\nKeep wrists stacked over elbows throughout.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=UYJsFzqdgK4"
            ),
            ExerciseEntity(
                name = "Dumbbell Pullover",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest & Lats",
                calorieBurnRate = 0.22,
                description = "A single-dumbbell pullover that stretches and builds the chest and lats through a long overhead arc.",
                howToSteps = "Lie on a bench holding one dumbbell with both hands above your chest.\nKeep a slight bend in the elbows.\nLower the dumbbell back behind your head until you feel a deep stretch.\nPull it back over your chest using your chest and lats.\nKeep your hips down and core braced throughout.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=Qc4L9I3pHnw"
            ),
            ExerciseEntity(
                name = "Cable Lateral Raise",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders",
                calorieBurnRate = 0.15,
                description = "Cable lateral raise that keeps constant tension on the side delts for wider, rounder shoulders.",
                howToSteps = "Set a cable pulley to the lowest position and stand side-on.\nGrip the handle with the hand furthest from the machine.\nWith a slight elbow bend, raise your arm out to the side to shoulder height.\nPause briefly at the top, leading with the elbow.\nLower under control. Avoid swinging or using momentum.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=zpbm-xRHB6k"
            ),
            ExerciseEntity(
                name = "Pike Push-ups",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders",
                calorieBurnRate = 0.20,
                description = "A bodyweight pressing movement in a pike position that heavily targets the shoulders, a stepping stone toward handstand push-ups.",
                howToSteps = "Start in a push-up position, then walk your feet in and raise your hips into an inverted V.\nKeep your arms straight and head between your arms to start.\nBend your elbows to lower the top of your head toward the floor.\nPress back up until arms are fully extended.\nKeep your hips high throughout to keep the load on the shoulders.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=fXgou2W10ok"
            ),
            ExerciseEntity(
                name = "Cable Chest Fly",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest",
                calorieBurnRate = 0.20,
                description = "Standing cable fly to isolate the pectoral muscles with constant tension throughout the movement.",
                howToSteps = "Set both cable pulleys at high position.\nGrab handles with palms facing inward.\nStep forward into a split stance.\nWith a slight bend in the elbow, sweep arms forward and together.\nSlowly return to start.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=taI4XduLpTk"
            ),
            ExerciseEntity(
                name = "Pec Deck Machine",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest",
                calorieBurnRate = 0.18,
                description = "Machine fly that isolates the chest with a fixed arc of motion for beginners and pre-exhaust work.",
                howToSteps = "Sit with back against pad, forearms against arm pads.\nBring arms together in front of you.\nSqueeze chest at peak contraction.\nSlowly open arms back to start.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=Z57CtFmRMxA"
            ),
            ExerciseEntity(
                name = "Barbell Overhead Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders",
                calorieBurnRate = 0.30,
                description = "The fundamental standing overhead press with a barbell to build raw shoulder power and core stability.",
                howToSteps = "Stand with barbell at shoulder height, grip shoulder-width.\nBrace core and press bar directly overhead.\nLock out arms at top.\nLower bar in a controlled arc back to shoulders.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=xe19t2_6yis"
            ),
            ExerciseEntity(
                name = "Dumbbell Shoulder Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders",
                calorieBurnRate = 0.28,
                description = "Pressing dumbbells overhead from shoulder level. Allows a more natural pressing arc and greater range of motion.",
                howToSteps = "Sit or stand holding dumbbells at shoulder height, palms facing forward.\nPress both dumbbells up until arms are fully extended.\nLower back to shoulder level with control.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=qEwKCR5JCog"
            ),
            ExerciseEntity(
                name = "Dumbbell Lateral Raises",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders",
                calorieBurnRate = 0.15,
                description = "Isolates the lateral head of the deltoid to build broader, wider shoulders.",
                howToSteps = "Stand with dumbbells at sides, slight bend in elbows.\nRaise both arms out to sides until parallel to the floor.\nPause briefly at the top.\nLower with control. Avoid swinging.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=3VcKaXpzqRo"
            ),
            ExerciseEntity(
                name = "Dumbbell Front Raises",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders (Front)",
                calorieBurnRate = 0.14,
                description = "Targets the anterior deltoid by raising dumbbells forward to shoulder height.",
                howToSteps = "Stand with dumbbells in front of thighs.\nRaise one or both arms forward to shoulder height.\nKeep a slight bend in the elbows.\nLower with control.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=soxrZlIl35U"
            ),
            ExerciseEntity(
                name = "Arnold Press",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Shoulders",
                calorieBurnRate = 0.26,
                description = "A rotational dumbbell press that hits all three heads of the deltoid in one movement, popularized by Arnold Schwarzenegger.",
                howToSteps = "Sit holding dumbbells at chin height, palms facing you.\nAs you press up, rotate palms to face forward.\nFully extend arms at the top.\nReverse the rotation as you lower.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=vj2w851ZHRM"
            ),
            ExerciseEntity(
                name = "Tricep Pushdown (Cable)",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Triceps",
                calorieBurnRate = 0.16,
                description = "Cable pushdown to isolate the triceps with constant tension throughout the entire rep.",
                howToSteps = "Attach a bar or rope to a high cable pulley.\nGrip the attachment, elbows at sides.\nPush down until arms are fully extended.\nSqueeze triceps at the bottom.\nSlowly return to start.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=2-LAMcpzODU"
            ),
            ExerciseEntity(
                name = "Overhead Tricep Extension",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Triceps",
                calorieBurnRate = 0.17,
                description = "Overhead extension using a dumbbell or cable to fully stretch and target the long head of the tricep.",
                howToSteps = "Hold one dumbbell with both hands overhead.\nKeep elbows close to head, pointing forward.\nLower the dumbbell behind your head.\nExtend arms back to full extension.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=_gsUck-7M74"
            ),
            ExerciseEntity(
                name = "Skull Crushers",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Triceps",
                calorieBurnRate = 0.18,
                description = "Lying barbell or EZ-bar extension that brutally isolates the triceps for mass building.",
                howToSteps = "Lie on a bench holding an EZ-bar above your chest, arms extended.\nKeeping upper arms fixed, hinge elbows to lower the bar toward your forehead.\nExtend arms back to full extension.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=d_KZxkY_0cM"
            ),
            ExerciseEntity(
                name = "Dumbbell Skull Crushers",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Triceps",
                calorieBurnRate = 0.17,
                description = "Lying dumbbell triceps extension that allows a neutral grip and independent arm control for balanced tricep development.",
                howToSteps = "Lie on a bench holding a dumbbell in each hand above your chest, palms facing each other.\nKeeping your upper arms still, bend your elbows to lower the dumbbells toward the sides of your head.\nPause briefly, then extend your elbows back to full extension.\nKeep shoulders, elbows, and wrists aligned throughout.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=dTjGqmR7ORg"
            ),
            ExerciseEntity(
                name = "Push-ups",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Chest",
                calorieBurnRate = 0.20,
                description = "The foundational bodyweight pushing movement targeting chest, shoulders, and triceps.",
                howToSteps = "Start in a plank position, hands shoulder-width apart.\nLower your chest to just above the floor by bending elbows.\nPush back up to starting position.\nKeep body in a straight line throughout.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=_l3ySVKYVJ8"
            ),
            ExerciseEntity(
                name = "Dips",
                category = "PUSH",
                type = "LIFT",
                bodyPart = "Triceps",
                calorieBurnRate = 0.22,
                description = "Parallel bar dips: a powerful compound bodyweight movement for triceps and chest.",
                howToSteps = "Grip parallel bars and support your body with arms extended.\nLower your body by bending elbows until upper arms are parallel to floor.\nPush back up to starting position.\nLean forward slightly to emphasize chest, stay upright for triceps.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=2z8JmcrW-As"
            ),
            ExerciseEntity(
                name = "Plank",
                category = "PUSH",
                type = "HOLD",
                bodyPart = "Core",
                calorieBurnRate = 0.15,
                description = "The fundamental isometric core hold that builds deep abdominal stability and total-body tension.",
                howToSteps = "Place forearms on floor, elbows under shoulders.\nExtend legs behind you, toes on floor.\nKeep body in a perfectly straight line from head to heels.\nEngage core and glutes throughout. Hold.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=pSHjTRCQxIw"
            ),

            // ==================== PULL ====================

            ExerciseEntity(
                name = "Barbell Deadlift",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back & Hamstrings",
                calorieBurnRate = 0.50,
                description = "The most fundamental compound lift. Pulling a loaded barbell from the floor engages the entire posterior chain.",
                howToSteps = "Stand with mid-foot under the bar, feet hip-width.\nHinge at hips, grip bar just outside your legs.\nFlatten your back, take a deep breath and brace.\nDrive through the floor with legs as the bar passes the knees, lock hips forward.\nLower bar by hinging at hips, then bend knees once it passes them.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=op9kVnSso6Q"
            ),
            ExerciseEntity(
                name = "Dumbbell Deadlift",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back & Hamstrings",
                calorieBurnRate = 0.42,
                description = "A conventional-stance deadlift using dumbbells, ideal for beginners learning the hip hinge with a lighter, more forgiving load.",
                howToSteps = "Stand with feet hip-width, a dumbbell in each hand in front of your thighs.\nHinge at the hips, pushing them back as you lower the dumbbells down the front of your legs.\nKeep your back flat and dumbbells close to your body.\nDrive through your heels and squeeze your glutes to stand back up.\nLock out at the top without leaning back.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=Ipi8_vz8_z0"
            ),
            ExerciseEntity(
                name = "Romanian Deadlift",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Hamstrings",
                calorieBurnRate = 0.40,
                description = "Hip-hinge dominant deadlift variation that maximally targets hamstrings and glutes through a long range of motion.",
                howToSteps = "Hold barbell at hip level, feet hip-width.\nKeeping knees slightly bent, hinge at hips pushing them back.\nSlide bar down your legs, keeping back flat.\nFeel a deep hamstring stretch at the bottom.\nDrive hips forward to return to standing.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=hCDzSR6bW10"
            ),
            ExerciseEntity(
                name = "Barbell Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.38,
                description = "Bent-over barbell row for building back thickness. The primary mass-building exercise for the lats and rhomboids.",
                howToSteps = "Stand with barbell, hinge forward until torso is nearly parallel to floor.\nKeep back flat and core braced.\nPull bar to your lower chest/upper abdomen.\nSqueeze shoulder blades together at the top.\nLower the bar with control.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=FWJR5Ve8bnQ"
            ),
            ExerciseEntity(
                name = "Dumbbell Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.35,
                description = "Single-arm dumbbell row on a bench. Great for correcting strength imbalances and targeting the lat.",
                howToSteps = "Place one hand and same-side knee on a flat bench.\nHold a dumbbell in the other hand, letting it hang.\nPull the dumbbell up toward your hip, elbow close to body.\nSqueeze at the top, lower with control.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=pYcpY20QaE8"
            ),
            ExerciseEntity(
                name = "Lat Pulldown",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Lats",
                calorieBurnRate = 0.30,
                description = "Cable machine exercise that simulates a pull-up, excellent for building wide lats and improving pull-up strength.",
                howToSteps = "Sit at the lat pulldown machine, thighs secured under pad.\nGrip the bar wider than shoulder-width, palms facing away.\nLean back slightly and pull the bar down to your upper chest.\nSqueeze your lats at the bottom.\nSlowly extend arms back to the top.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=CAwf7n6Luuc"
            ),
            ExerciseEntity(
                name = "Close-Grip Lat Pulldown",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Lats",
                calorieBurnRate = 0.28,
                description = "Neutral-grip lat pulldown variation that emphasizes lower lats and allows for a stronger pulling position.",
                howToSteps = "Attach a V-bar or close-grip handle.\nSit with thighs secured, grip the handle.\nPull down to upper chest, elbows travelling straight down.\nSqueeze lats at bottom, extend arms slowly.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=jdhf0oKZWE8"
            ),
            ExerciseEntity(
                name = "Seated Cable Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.28,
                description = "Seated cable row with a V-bar to build mid-back thickness and improve posture.",
                howToSteps = "Sit at the cable row machine, feet on the footrests.\nGrip the V-bar handle, sit tall.\nPull the handle to your lower abdomen, driving elbows back.\nSqueeze shoulder blades at the end.\nExtend arms forward with a slight forward lean.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=GZbfZ033f74"
            ),
            ExerciseEntity(
                name = "Pull-ups",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.40,
                description = "The gold standard of bodyweight pulling exercises. Overhand grip pull-up for lat width and upper back development.",
                howToSteps = "Hang from a bar with a wide overhand grip.\nPull your chest up toward the bar, leading with your elbows.\nChin clears the bar at the top.\nLower yourself with full control to a dead hang.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=aAggnpPyR6E"
            ),
            ExerciseEntity(
                name = "Chin-ups",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back & Biceps",
                calorieBurnRate = 0.38,
                description = "Underhand grip pull-up that places more emphasis on the biceps and lower lats.",
                howToSteps = "Hang from a bar with a shoulder-width underhand grip.\nPull yourself up until your chin is above the bar.\nSqueeze at the top.\nLower with control to a dead hang.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=e1YSApl-QcM"
            ),
            ExerciseEntity(
                name = "Inverted Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.30,
                description = "The horizontal-pull bodyweight equivalent of a barbell or dumbbell row, using a fixed bar at an angle to your body.",
                howToSteps = "Set a bar at hip height in a rack, or use rings/a Smith machine.\nLie under the bar and grip it slightly wider than shoulder-width.\nKeep your body in a straight line from head to heels.\nPull your chest up to the bar, squeezing your shoulder blades together.\nLower with control to full arm extension. Walk feet further out to make it harder.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=Fl0UMfdEzsE"
            ),
            ExerciseEntity(
                name = "Face Pulls",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Shoulders (Rear)",
                calorieBurnRate = 0.14,
                description = "Cable rear-delt exercise that improves posture, shoulder health, and develops the posterior deltoid.",
                howToSteps = "Set a rope attachment at face height on a cable machine.\nGrip both ends with pronated hands.\nPull the rope toward your face, flaring elbows out.\nSeparate the rope ends at your ears at the peak.\nReturn with control.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=rep-qVOkqgk"
            ),
            ExerciseEntity(
                name = "Dumbbell Bicep Curls",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Biceps",
                calorieBurnRate = 0.18,
                description = "The classic bicep isolation exercise using dumbbells with a supinating grip for a full contraction.",
                howToSteps = "Stand holding dumbbells at your sides, palms facing forward.\nCurl the weights up toward your shoulders, rotating palms as you lift.\nSqueeze biceps at the top.\nLower slowly.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=ykJmrZ5v0Oo"
            ),
            ExerciseEntity(
                name = "Barbell Bicep Curl",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Biceps",
                calorieBurnRate = 0.20,
                description = "The heavy barbell curl for maximum bicep overload and strength building.",
                howToSteps = "Stand with a barbell, underhand grip shoulder-width apart.\nKeeping elbows at sides, curl the bar up to shoulder level.\nSqueeze at the top.\nLower slowly in a controlled manner.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=kwG2ipFRgfo"
            ),
            ExerciseEntity(
                name = "Hammer Curls",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Biceps & Brachialis",
                calorieBurnRate = 0.17,
                description = "Neutral-grip curl that targets the brachialis and brachioradialis, building arm thickness.",
                howToSteps = "Hold dumbbells at sides with neutral grip (palms facing body).\nCurl weights up keeping palms facing each other throughout.\nPeak contraction at shoulder height.\nLower with control.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=zC3nLlEvin4"
            ),
            ExerciseEntity(
                name = "Cable Bicep Curl",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Biceps",
                calorieBurnRate = 0.16,
                description = "Cable curl provides constant tension on the bicep throughout the entire range of motion.",
                howToSteps = "Attach a straight bar or EZ-bar to a low cable pulley.\nStand facing the machine and curl the bar up to shoulder level.\nSqueeze biceps at top.\nLower with controlled resistance.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=NFzTWp2qpiE"
            ),
            ExerciseEntity(
                name = "Preacher Curl",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Biceps",
                calorieBurnRate = 0.15,
                description = "Curling from a preacher bench pad isolates the bicep by eliminating body swing and cheating.",
                howToSteps = "Sit at a preacher bench, rest upper arms on the pad.\nGrip an EZ-bar or dumbbells.\nCurl the weight up to shoulder level, squeezing at the top.\nLower until arms are nearly extended.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=fIWP-FRFNU0"
            ),
            ExerciseEntity(
                name = "T-Bar Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.36,
                description = "A powerful back thickness exercise using a T-bar machine or landmine attachment.",
                howToSteps = "Stand over a T-bar or landmine, straddling the bar.\nGrip the handles and hinge forward.\nRow the weight toward your chest.\nSqueeze back muscles at the top.\nLower with control.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=KDEl3AmZbVE"
            ),
            ExerciseEntity(
                name = "Chest-Supported Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Back",
                calorieBurnRate = 0.32,
                description = "Row performed lying face-down on an incline bench, eliminating lower back stress and isolating the upper back.",
                howToSteps = "Set an incline bench to 45 degrees.\nLie face-down with chest on the pad.\nGrip dumbbells and let arms hang.\nRow both dumbbells up toward your hips.\nSqueeze shoulder blades, lower slowly.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=FTwvmczf7bE"
            ),
            ExerciseEntity(
                name = "Hollow Body Hold",
                category = "PULL",
                type = "HOLD",
                bodyPart = "Core",
                calorieBurnRate = 0.15,
                description = "Gymnastics-derived core strengthening hold that teaches full-body tension and a strong braced position.",
                howToSteps = "Lie on your back with arms extended overhead.\nPress your lower back firmly into the floor.\nLift your shoulder blades and legs slightly off the floor.\nKeep the core tight and body in a 'banana' shape. Hold.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=LlDNef_Ztsc"
            ),
            ExerciseEntity(
                name = "Reverse Fly (Dumbbell)",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Shoulders (Rear)",
                calorieBurnRate = 0.14,
                description = "Bent-over dumbbell fly that targets the rear deltoids and upper back for better posture.",
                howToSteps = "Hinge forward at hips until torso is nearly horizontal.\nHold dumbbells hanging below chest.\nWith slight bend in elbows, raise arms out to sides.\nSqueeze rear delts at the top.\nLower with control.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=shYSBJOFBeM"
            ),
            ExerciseEntity(
                name = "Shrugs",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Traps",
                calorieBurnRate = 0.15,
                description = "Shoulder shrug with a barbell or dumbbells to build the upper trapezius muscle.",
                howToSteps = "Hold barbell or dumbbells at arms' length in front of body.\nRaise shoulders directly upward as high as possible.\nHold briefly at the top.\nLower with control. Do not roll shoulders.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=cJRVVxmytaM"
            ),
            ExerciseEntity(
                name = "Dumbbell Upright Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Traps & Shoulders",
                calorieBurnRate = 0.18,
                description = "A vertical pulling movement with dumbbells that builds the traps and side delts.",
                howToSteps = "Stand holding a dumbbell in each hand in front of your thighs, palms facing you.\nKeeping the dumbbells close to your body, pull them straight up toward chest height.\nLead with your elbows, keeping them higher than the wrists.\nStop when your upper arms reach parallel; don't shrug past that.\nLower the dumbbells under control.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=K0dYqPCaO14"
            ),
            ExerciseEntity(
                name = "Barbell Upright Row",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Traps & Shoulders",
                calorieBurnRate = 0.20,
                description = "A vertical pulling movement with a barbell that builds the traps and side delts under a heavier, fixed load.",
                howToSteps = "Stand holding a barbell with an overhand grip, hands slightly less than shoulder-width apart.\nLet the bar rest against your thighs with arms extended.\nPull the bar straight up toward your chin, leading with your elbows.\nKeep the bar close to your body and elbows higher than wrists.\nStop around shoulder height, then lower with control.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=Ljq6ZW4NSTo"
            ),
            ExerciseEntity(
                name = "Concentration Curl",
                category = "PULL",
                type = "LIFT",
                bodyPart = "Biceps",
                calorieBurnRate = 0.15,
                description = "A seated single-arm dumbbell curl braced against the thigh that strictly isolates the biceps for a strong peak contraction.",
                howToSteps = "Sit on a bench holding a dumbbell, leaning slightly forward.\nRest the back of your working arm against the inside of your thigh.\nLet the dumbbell hang at arm's length, then curl it up toward your shoulder.\nSqueeze the biceps hard at the top.\nLower slowly to a full stretch. Keep the upper arm still throughout.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=0AUGkch3tzc"
            ),

            // ==================== LOWER_BODY ====================

            ExerciseEntity(
                name = "Barbell Back Squat",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.48,
                description = "The king of lower body exercises. Bar on your upper back, squat to parallel to build quads, glutes, and overall lower body power.",
                howToSteps = "Place barbell across upper traps, feet shoulder-width.\nBreath, brace core.\nPush knees out and descend until thighs are parallel to floor.\nDrive up through heels, push knees out.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=ultWZbUMPL8"
            ),
            ExerciseEntity(
                name = "Front Squat",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads",
                calorieBurnRate = 0.45,
                description = "Barbell squat with the bar held in a front rack position to emphasize the quadriceps and maintain a more upright torso.",
                howToSteps = "Rest barbell on front delts with elbows forward.\nFeet shoulder-width, toes slightly out.\nBreath and brace, descend keeping torso upright.\nDrive up through the whole foot.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=m4ytaCJZpl0"
            ),
            ExerciseEntity(
                name = "Dumbbell Squat",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.32,
                description = "A squat holding a dumbbell at each shoulder (rack position). Loads the legs without needing a barbell or rack.",
                howToSteps = "Hold a dumbbell at each shoulder, elbows up and palms facing in.\nStand with feet shoulder-width apart, toes slightly out.\nSquat down until thighs are parallel to the floor, keeping your chest tall and elbows high.\nDrive through your heels to stand back up.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=QSleSxhvs7s"
            ),
            ExerciseEntity(
                name = "Goblet Squat",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.30,
                description = "Holding a dumbbell or kettlebell at the chest while squatting. Great for beginners and high-rep work.",
                howToSteps = "Hold a dumbbell vertically at chest height.\nFeet shoulder-width, toes slightly out.\nSquat down keeping the dumbbell close to your body.\nDrive heels into floor to stand.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=MxsFDhcyFyE"
            ),
            ExerciseEntity(
                name = "Leg Press",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads",
                calorieBurnRate = 0.38,
                description = "Machine-based leg exercise allowing heavy loading with less spinal compression than barbell squats.",
                howToSteps = "Sit on the leg press machine with back flat against pad.\nPlace feet shoulder-width on the platform.\nRelease the safety, lower the weight by bending knees to 90 degrees.\nPress through your whole foot back to start. Don't lock knees.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=IZxyjW7MPJQ"
            ),
            ExerciseEntity(
                name = "Hack Squat (Machine)",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads",
                calorieBurnRate = 0.40,
                description = "Machine squat that places the load through a fixed plane, heavily targeting the quadriceps.",
                howToSteps = "Place feet on the hack squat platform.\nShoulders under the pads, disengage safety.\nDescend by bending knees, keeping back against the pad.\nPush through feet to return.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=EdtPAT_1Mwg"
            ),
            ExerciseEntity(
                name = "Dumbbell Walking Lunges",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.30,
                description = "Walking lunges holding dumbbells, adding load to build single-leg strength, balance, and glutes.",
                howToSteps = "Stand holding a dumbbell in each hand at your sides.\nStep forward with one foot, lowering back knee toward the floor.\nPush off the front foot to bring rear foot forward.\nAlternate legs with each step.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/results?search_query=dumbbell+walking+lunges+form"
            ),
            ExerciseEntity(
                name = "Dumbbell Reverse Lunge",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.30,
                description = "A backward-stepping lunge holding dumbbells, loading the quads and glutes while staying easier on the knees.",
                howToSteps = "Stand tall holding a dumbbell in each hand at your sides.\nStep one foot back and lower until both knees are bent about 90 degrees.\nKeep most of your weight on the front foot.\nDrive through the front heel to return to standing.\nAlternate legs each rep.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/results?search_query=dumbbell+reverse+lunge+form"
            ),
            ExerciseEntity(
                name = "Dumbbell Calf Raise",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Calves",
                calorieBurnRate = 0.14,
                description = "Standing calf raise holding dumbbells to build the gastrocnemius under load.",
                howToSteps = "Stand on the edge of a step or flat ground, holding a dumbbell in each hand.\nRise up on your toes as high as possible.\nHold briefly at the top.\nLower your heels slowly as far as comfortable.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/results?search_query=dumbbell+standing+calf+raise+form"
            ),
            ExerciseEntity(
                name = "Dumbbell Step-ups",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.25,
                description = "Step-ups holding dumbbells to build single-leg quad and glute strength under load.",
                howToSteps = "Stand in front of a sturdy bench or box, holding a dumbbell in each hand.\nStep up with one foot, pressing through heel to stand on the box.\nBring other foot up.\nStep back down one foot at a time. Alternate lead leg.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/results?search_query=dumbbell+step+ups+form"
            ),
            ExerciseEntity(
                name = "Walking Lunges",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.30,
                description = "Dynamic lunge variation building unilateral leg strength, balance, and glute activation.",
                howToSteps = "Stand tall with your hands on your hips or at your sides.\nStep forward with one foot, lowering back knee toward the floor.\nPush off the front foot to bring rear foot forward.\nAlternate legs with each step.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=L8fvypPrzzs"
            ),
            ExerciseEntity(
                name = "Bulgarian Split Squat",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.35,
                description = "Single-leg squat with the rear foot elevated. One of the most effective unilateral leg exercises.",
                howToSteps = "Stand facing away from a bench, rear foot elevated on it.\nHold dumbbells at sides.\nLower your back knee toward the floor.\nKeep torso upright and drive up through front heel.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=2C-uNgKwPLE"
            ),
            ExerciseEntity(
                name = "Barbell Lunge",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.38,
                description = "A loaded lunge with a barbell on the back, building unilateral quad and glute strength under heavier load.",
                howToSteps = "Set a barbell across your upper back as you would for a squat.\nStep forward into a lunge, lowering your back knee toward the floor.\nKeep your torso upright and front knee tracking over the foot.\nDrive through the front heel to return to standing.\nAlternate legs each rep, bracing your core throughout.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=WEKqlj3Vtg8"
            ),
            ExerciseEntity(
                name = "Reverse Lunge",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.30,
                description = "A lunge stepping backward instead of forward, easier on the knees while still building the quads and glutes.",
                howToSteps = "Stand tall with your hands on your hips or at your sides.\nStep one foot back and lower until both knees are bent about 90 degrees.\nKeep most of your weight on the front foot.\nDrive through the front heel to return to standing.\nAlternate legs each rep.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=u_zSfK5ZFU4"
            ),
            ExerciseEntity(
                name = "Good Mornings",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Hamstrings",
                calorieBurnRate = 0.32,
                description = "A barbell hip-hinge with the bar on your back that strengthens the hamstrings, glutes, and lower back. Start light.",
                howToSteps = "Set a barbell across your upper back as in a low-bar squat.\nStand with feet hip-width and a soft bend in the knees.\nHinge at the hips, pushing them back and lowering your torso toward parallel.\nKeep your back flat and feel a stretch in the hamstrings.\nDrive your hips forward to return to standing.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=YA-h3n9L4YU"
            ),
            ExerciseEntity(
                name = "Dumbbell Romanian Deadlift",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Hamstrings",
                calorieBurnRate = 0.38,
                description = "Hip-hinge movement with dumbbells targeting the hamstrings and glutes through a long range of motion.",
                howToSteps = "Stand with dumbbells at hip level.\nHinge at hips, pushing them back, sliding weights down legs.\nFeel deep hamstring stretch.\nSqueeze glutes and drive hips forward to stand.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=QbbURJEUALw"
            ),
            ExerciseEntity(
                name = "Leg Curl (Machine)",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Hamstrings",
                calorieBurnRate = 0.22,
                description = "Seated or lying leg curl machine to isolate the hamstrings.",
                howToSteps = "Lie or sit in the machine with pads behind ankles.\nCurl your legs toward your glutes.\nSqueeze hamstrings at peak contraction.\nLower with control. Don't let weight slam.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=1Tq3QdYUuHs"
            ),
            ExerciseEntity(
                name = "Leg Extension (Machine)",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads",
                calorieBurnRate = 0.20,
                description = "Machine-based quad isolation exercise. Great for pre-exhaust or finishing sets.",
                howToSteps = "Sit in the machine with pads over your ankles.\nExtend legs until fully straight.\nSqueeze quads at the top.\nLower weight back down with control.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=ljO4jkwv8fQ"
            ),
            ExerciseEntity(
                name = "Hip Thrust",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Glutes",
                calorieBurnRate = 0.28,
                description = "The premier glute-building exercise. Drive a loaded barbell upward using glute power while back is on a bench.",
                howToSteps = "Sit on the floor with your upper back against a bench.\nRoll a barbell over your hips with a pad.\nFeet flat on the floor, hip-width.\nDrive hips up by squeezing glutes.\nPause at the top, lower with control.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=xDmFkJxPzeM"
            ),
            ExerciseEntity(
                name = "Glute Bridge",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Glutes",
                calorieBurnRate = 0.18,
                description = "Bodyweight or loaded glute bridge for glute activation and hip extension strength.",
                howToSteps = "Lie on your back, knees bent, feet flat on floor.\nPush through your heels to raise your hips.\nSqueeze glutes at the top.\nLower your hips back down.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=OUgsJ8-Vi0E"
            ),
            ExerciseEntity(
                name = "Standing Calf Raise",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Calves",
                calorieBurnRate = 0.14,
                description = "Raise up on your toes to build the gastrocnemius calf muscle.",
                howToSteps = "Stand on the edge of a step or flat ground.\nRise up on your toes as high as possible.\nHold briefly at the top.\nLower your heels as far as comfortable below step level.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=SorIB5_zO9A"
            ),
            ExerciseEntity(
                name = "Seated Calf Raise",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Calves",
                calorieBurnRate = 0.12,
                description = "Seated machine calf raise that targets the soleus muscle.",
                howToSteps = "Sit at the machine with the pad resting on your lower thighs.\nRaise your heels by pressing on the balls of your feet.\nFull extension at the top, full stretch at the bottom.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=JbyjNymZOt0"
            ),
            ExerciseEntity(
                name = "Sumo Deadlift",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Glutes & Hamstrings",
                calorieBurnRate = 0.46,
                description = "Wide-stance deadlift variation that places more emphasis on the inner thighs, glutes, and quads.",
                howToSteps = "Stand with feet wide, toes pointing outward.\nGrip the bar inside your legs.\nKeep chest tall and back flat.\nDrive through heels and push knees outward as you stand.\nLower with control.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=wQHSYDSgDn8"
            ),
            ExerciseEntity(
                name = "Dumbbell Sumo Deadlift",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Glutes & Hamstrings",
                calorieBurnRate = 0.40,
                description = "A wide-stance deadlift using a single dumbbell, emphasizing the inner thighs and glutes with a beginner-friendly setup.",
                howToSteps = "Stand over a dumbbell with feet wider than shoulder-width, toes pointed out.\nSquat down and grip the dumbbell with both hands in the center of your body.\nKeep your back flat and chest tall.\nDrive through your heels, pushing your knees outward as you stand.\nLower with control back to the floor.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=xgb_WrJ_xtw"
            ),
            ExerciseEntity(
                name = "Bodyweight Squats",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.22,
                description = "Simple unloaded squat for warm-ups, high-rep conditioning, or beginners.",
                howToSteps = "Stand feet shoulder-width, toes slightly out.\nLower hips until thighs parallel to floor.\nKeep chest up and knees over toes.\nStand back up.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=C_VtOYc6j5c"
            ),
            ExerciseEntity(
                name = "Step-ups",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 0.25,
                description = "Unilateral exercise stepping up onto a box to build quad and glute strength.",
                howToSteps = "Stand in front of a sturdy bench or box.\nStep up with one foot, pressing through heel to stand on the box.\nBring other foot up.\nStep back down one foot at a time. Alternate lead leg.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=dQqApCGd5Ss"
            ),
            ExerciseEntity(
                name = "Side Plank",
                category = "LOWER_BODY",
                type = "HOLD",
                bodyPart = "Core",
                calorieBurnRate = 0.12,
                description = "Lateral isometric hold targeting the obliques and lateral core stabilizers.",
                howToSteps = "Lie on your side with forearm on the floor, elbow under shoulder.\nStack your feet or place one in front.\nLift your hips off the floor to form a straight line.\nHold, keeping core tight and hips elevated.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=XeN4pEZZJNI"
            ),
            ExerciseEntity(
                name = "Ab Wheel Rollout",
                category = "LOWER_BODY",
                type = "LIFT",
                bodyPart = "Core",
                calorieBurnRate = 0.20,
                description = "One of the most effective core exercises. Rolling out with an ab wheel challenges anti-extension core strength.",
                howToSteps = "Kneel on the floor holding an ab wheel.\nRoll forward, extending your body toward the floor.\nGo as far as you can while maintaining tension.\nPull back using your core, not your arms.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=rqiTPdK1c_I"
            ),

            // ==================== FULL_BODY (equipment-free, rep-based) ====================

            ExerciseEntity(
                name = "Jumping Jacks",
                category = "FULL_BODY",
                type = "LIFT",
                bodyPart = "Full Body",
                calorieBurnRate = 8.0,
                description = "A classic full-body warm-up jump that raises the heart rate with zero equipment.",
                howToSteps = "Stand tall with feet together and arms at your sides.\nJump while spreading your feet wide and swinging your arms overhead.\nJump again to bring feet together and arms back down.\nKeep a steady rhythm and land softly on the balls of your feet.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=uLVt6u15L98"
            ),
            ExerciseEntity(
                name = "High Knees",
                category = "FULL_BODY",
                type = "LIFT",
                bodyPart = "Full Body",
                calorieBurnRate = 9.0,
                description = "Running in place while driving the knees to hip height — a high-tempo heart-rate spiker.",
                howToSteps = "Stand tall with feet hip-width apart.\nRun in place, driving each knee up to hip height.\nPump your arms in rhythm and stay on the balls of your feet.\nKeep your core tight and torso upright throughout.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=WofWmk-4qU4"
            ),
            ExerciseEntity(
                name = "Burpees",
                category = "FULL_BODY",
                type = "LIFT",
                bodyPart = "Full Body",
                calorieBurnRate = 10.0,
                description = "The all-in-one conditioning move: squat, plank, push-up, and jump in a single rep.",
                howToSteps = "From standing, squat down and place your hands on the floor.\nKick your feet back into a plank (add a push-up if you like).\nJump your feet back toward your hands.\nExplode up into a jump with arms overhead, then repeat.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=OO7-dWIy0W8"
            ),
            ExerciseEntity(
                name = "Mountain Climbers",
                category = "FULL_BODY",
                type = "LIFT",
                bodyPart = "Core & Full Body",
                calorieBurnRate = 9.0,
                description = "A plank-position sprint that torches the core while keeping the heart rate high.",
                howToSteps = "Start in a high plank, wrists under shoulders.\nDrive one knee toward your chest, then quickly switch legs.\nKeep your hips level and core braced — don't let them bounce.\nBuild up to a fast, running-like rhythm.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=cnyTQDSE884"
            ),
            ExerciseEntity(
                name = "Butt Kicks",
                category = "FULL_BODY",
                type = "LIFT",
                bodyPart = "Hamstrings & Calves",
                calorieBurnRate = 8.0,
                description = "Jogging in place while kicking your heels to your glutes — great for pace and hamstring activation.",
                howToSteps = "Jog in place, kicking each heel up toward your glutes.\nKeep knees pointing down and torso upright.\nPump your arms as if running.\nIncrease the tempo as you warm up.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=oMW59TKZvaI"
            ),
            ExerciseEntity(
                name = "Skater Jumps",
                category = "FULL_BODY",
                type = "LIFT",
                bodyPart = "Quads & Glutes",
                calorieBurnRate = 8.5,
                description = "Side-to-side speed-skater hops that build lateral power, balance, and conditioning.",
                howToSteps = "Stand on one leg with a slight knee bend.\nLeap sideways onto the other foot, swinging your arms across your body.\nLand softly, letting the trailing leg sweep behind you.\nImmediately push off to the other side and keep alternating.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=9_jLW6VkU8A"
            ),

            // ==================== CARDIO ====================

            ExerciseEntity(
                name = "Running",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 10.0,
                description = "Steady-state or interval running for cardiovascular conditioning and calorie burn.",
                howToSteps = "Warm up with a brisk walk for 5 minutes.\nMaintain an upright posture with a slight forward lean.\nLand mid-foot, not heel.\nBreath rhythmically.\nCool down with a slow jog and stretch.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=_kGESn8ArrU"
            ),
            ExerciseEntity(
                name = "Walking",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 4.0,
                description = "Steady brisk walking for active recovery, low-impact cardio, and daily step count.",
                howToSteps = "Walk at a brisk, purposeful pace.\nSwing arms naturally.\nKeep shoulders relaxed and down.\nMaintain upright posture.",
                impactLevel = "LOW",
                youtubeUrl = "https://www.youtube.com/watch?v=ZllXIKITzfg"
            ),
            ExerciseEntity(
                name = "Cycling",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 6.0,
                description = "Stationary bike or road cycling for lower-body cardio with minimal joint impact.",
                howToSteps = "Adjust seat height so knee has a slight bend at bottom of pedal stroke.\nPedal at a steady cadence of 70-90 RPM.\nMaintain a flat back and slight forward lean.\nBreathe consistently throughout.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=YeHSHwBXbAU"
            ),
            ExerciseEntity(
                name = "Elliptical Trainer (EFX)",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 7.0,
                description = "Low-impact full-body cardio machine that mimics running motion without the ground impact.",
                howToSteps = "Step onto pedals and grip the handles.\nMove feet in a smooth elliptical motion.\nPush and pull the handles to engage upper body.\nMaintain upright posture and steady breathing.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=Q0O5fJjlCQQ"
            ),
            ExerciseEntity(
                name = "Rowing Machine",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 8.0,
                description = "Full-body cardio that simulates rowing and provides one of the highest calorie burns of any cardio machine.",
                howToSteps = "Sit on the seat and strap feet in.\nStart with legs bent, arms extended, leaning slightly forward.\nDrive with legs first, then lean back, then pull handle to lower chest.\nReverse: arms extend, body forward, knees bend.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=bqVgDaMsK8w"
            ),
            ExerciseEntity(
                name = "Jump Rope",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 11.0,
                description = "High-intensity cardio using a jump rope to improve coordination, footwork, and cardiovascular fitness.",
                howToSteps = "Hold handles with arms slightly bent, elbows near waist.\nSpin the rope using wrists, not arms.\nJump with both feet, clearing the rope with minimal air time.\nKeep a consistent rhythm.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=FJmRQ5iTXKE"
            ),
            ExerciseEntity(
                name = "Stair Climber",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Cardio",
                calorieBurnRate = 9.0,
                description = "Stair climbing machine that builds cardiovascular fitness and lower body endurance simultaneously.",
                howToSteps = "Step onto the machine and hold rails lightly for balance only.\nStep at a comfortable but challenging pace.\nMaintain upright posture, don't lean heavily on rails.\nKeep full foot contact on each step.",
                impactLevel = "MEDIUM",
                youtubeUrl = "https://www.youtube.com/watch?v=SZU9Rm0sNOo"
            ),
            ExerciseEntity(
                name = "Battle Ropes",
                category = "CARDIO",
                type = "CARDIO",
                bodyPart = "Full Body",
                calorieBurnRate = 10.5,
                description = "High-intensity interval training using heavy ropes to challenge cardiovascular system and build power.",
                howToSteps = "Anchor ropes around a sturdy object. Stand in an athletic stance.\nGrip one end in each hand.\nCreate alternating waves by rapidly raising and lowering arms.\nKeep core engaged and knees slightly bent.",
                impactLevel = "HIGH",
                youtubeUrl = "https://www.youtube.com/watch?v=pQb2xIGioyQ"
            )
        ).map {
            it.copy(
                equipment = inferEquipmentForExercise(it.name),
                // Difficulty is proxied from impactLevel (which primarily drives rest-timer
                // length), except for basic bodyweight cardio: those are high-impact in the
                // rest-timer sense but skill-wise accessible, and deriving them as HARD
                // locked Easy-ceiling users out of the CARDIO day entirely.
                difficulty = when (it.name) {
                    "Jumping Jacks", "High Knees", "Butt Kicks" -> com.example.workoutbuddy.data.Difficulty.EASY.name
                    "Mountain Climbers", "Skater Jumps" -> com.example.workoutbuddy.data.Difficulty.MEDIUM.name
                    else -> difficultyFromImpactLevel(it.impactLevel).name
                },
                usesWeight = it.type == "LIFT" && it.name !in WEIGHTLESS_LIFT_NAMES
            )
        }
    }
}
