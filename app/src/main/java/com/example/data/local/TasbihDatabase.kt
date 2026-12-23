package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [DhikrEntity::class, TasbihEventEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class TasbihDatabase : RoomDatabase() {

    abstract fun tasbihDao(): TasbihDao

    companion object {
        @Volatile
        private var INSTANCE: TasbihDatabase? = null

        fun getInstance(context: Context): TasbihDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TasbihDatabase::class.java,
                    "tasbih_sawti.db",
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.tasbihDao()?.insertAllDhikr(defaultDhikrSeed())
                            }
                        }
                    })
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultDhikrSeed(): List<DhikrEntity> = listOf(
            DhikrEntity(
                title = "سبحان الله",
                displayVocalized = "سُبْحَانَ اللَّه",
                synonymsCsv = "سبحان الله, سبحانلله, سبحن الله, صبحان الله",
                targetCount = 33,
                sortOrder = 1,
            ),
            DhikrEntity(
                title = "الحمد لله",
                displayVocalized = "الْحَمْدُ لِلَّه",
                synonymsCsv = "الحمد لله, الحمدلله, حمد لله, الحمدو لله",
                targetCount = 33,
                sortOrder = 2,
            ),
            DhikrEntity(
                title = "الله أكبر",
                displayVocalized = "اللَّهُ أَكْبَر",
                synonymsCsv = "الله أكبر, الله اكبر, اللهو اكبر, اللهاكبر",
                targetCount = 34,
                sortOrder = 3,
            ),
            DhikrEntity(
                title = "لا إله إلا الله",
                displayVocalized = "لَا إِلَٰهَ إِلَّا اللَّه",
                synonymsCsv = "لا إله إلا الله, لا اله الا الله, لاإله إلا الله, لاله الا الله",
                targetCount = 100,
                sortOrder = 4,
            ),
            DhikrEntity(
                title = "سبحان الله وبحمده",
                displayVocalized = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
                synonymsCsv = "سبحان الله وبحمده, سبحان الله و بحمده, سبحان الله بحمده",
                targetCount = 100,
                sortOrder = 5,
            ),
            DhikrEntity(
                title = "سبحان الله العظيم",
                displayVocalized = "سُبْحَانَ اللَّهِ الْعَظِيم",
                synonymsCsv = "سبحان الله العظيم, سبحان الله العليم العظيم, سبحان لله العظيم",
                targetCount = 100,
                sortOrder = 6,
            ),
            DhikrEntity(
                title = "أستغفر الله",
                displayVocalized = "أَسْتَغْفِرُ اللَّه",
                synonymsCsv = "أستغفر الله, استغفر الله, استغفرالله, اصتغفر الله, استغفر الله العظيم",
                targetCount = 100,
                sortOrder = 7,
            ),
            DhikrEntity(
                title = "لا حول ولا قوة إلا بالله",
                displayVocalized = "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّه",
                synonymsCsv = "لا حول ولا قوة إلا بالله, لا حول ولا قوه الا بالله, لاحول ولا قوة الا بالله, لا حوله ولا قوه الا بالله",
                targetCount = 100,
                sortOrder = 8,
            ),
            DhikrEntity(
                title = "الصلاة على النبي",
                displayVocalized = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ ﷺ",
                synonymsCsv = "اللهم صل على محمد, اللهم صلي على محمد, اللهم صل وسلم على نبينا محمد, صلى الله عليه وسلم, اللهم صل على سيدنا محمد, عليه الصلاة والسلام, صلي الله عليه وسلم, صلوات الله عليه",
                targetCount = 100,
                sortOrder = 9,
            ),
            DhikrEntity(
                title = "لا إله إلا أنت سبحانك إني كنت من الظالمين",
                displayVocalized = "لَا إِلَٰهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ",
                synonymsCsv = "لا اله الا انت سبحانك اني كنت من الظالمين, سبحانك اني كنت من الظالمين, إني كنت من الظالمين",
                targetCount = 40,
                sortOrder = 10,
            ),
            DhikrEntity(
                title = "حسبنا الله ونعم الوكيل",
                displayVocalized = "حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ",
                synonymsCsv = "حسبنا الله ونعم الوكيل, حسبي الله ونعم الوكيل, حسبنا الله و نعم الوكيل",
                targetCount = 100,
                sortOrder = 11,
            ),
        )
    }
}
