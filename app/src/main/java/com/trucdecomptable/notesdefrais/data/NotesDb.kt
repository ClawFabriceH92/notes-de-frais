package com.trucdecomptable.notesdefrais.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface NotesDao {

    @Query("SELECT * FROM projets WHERE archiveLe IS NULL ORDER BY creeLe DESC")
    fun projets(): Flow<List<Projet>>

    /** 0 = pas de filtre : tous les projets, comme avant les profils. */
    @Query(
        "SELECT * FROM projets WHERE (profilId = :profilId OR :profilId = 0) " +
            "AND archiveLe IS NULL ORDER BY creeLe DESC",
    )
    fun projetsDuProfil(profilId: Long): Flow<List<Projet>>

    /** Les projets rangés, du plus récemment archivé au plus ancien. */
    @Query(
        "SELECT * FROM projets WHERE (profilId = :profilId OR :profilId = 0) " +
            "AND archiveLe IS NOT NULL ORDER BY archiveLe DESC",
    )
    fun projetsArchives(profilId: Long): Flow<List<Projet>>

    @Query("UPDATE projets SET archiveLe = :horodatage WHERE id = :id")
    suspend fun archiverProjet(id: Long, horodatage: Long)

    @Query("UPDATE projets SET archiveLe = NULL WHERE id = :id")
    suspend fun desarchiverProjet(id: Long)

    /** Les justificatifs sont partis à la comptabilité : on garde la date. */
    @Query("UPDATE projets SET justificatifsEnvoyesLe = :horodatage WHERE id = :id")
    suspend fun marquerJustificatifsEnvoyes(id: Long, horodatage: Long)

    @Query("SELECT * FROM projets ORDER BY creeLe DESC")
    suspend fun tousLesProjets(): List<Projet>

    @Insert
    suspend fun ajouterProjet(projet: Projet): Long

    @Update
    suspend fun majProjet(projet: Projet)

    @Query("SELECT * FROM projets WHERE id = :id")
    suspend fun projet(id: Long): Projet?

    @Query("DELETE FROM projets WHERE id = :id")
    suspend fun supprimerProjet(id: Long)

    @Query("SELECT * FROM depenses WHERE projetId = :projetId AND corbeilleLe IS NULL ORDER BY date DESC, creeLe DESC")
    fun depenses(projetId: Long): Flow<List<Depense>>

    @Query("SELECT * FROM depenses WHERE projetId = :projetId AND corbeilleLe IS NULL ORDER BY date ASC, creeLe ASC")
    suspend fun depensesSync(projetId: Long): List<Depense>

    /** Sauvegarde : la corbeille comprise, pour ne rien perdre à la restauration. */
    @Query("SELECT * FROM depenses ORDER BY date ASC")
    suspend fun toutesLesDepenses(): List<Depense>

    /**
     * Toutes les dépenses non jetées d'un profil, projets confondus : c'est la
     * matière de l'envoi rapide par e-mail, qui ne demande aucune note de frais
     * à remplir.
     */
    @Query(
        "SELECT d.* FROM depenses d INNER JOIN projets p ON d.projetId = p.id " +
            "WHERE p.profilId = :profilId AND d.corbeilleLe IS NULL ORDER BY d.date ASC, d.creeLe ASC",
    )
    suspend fun depensesDuProfil(profilId: Long): List<Depense>

    /** Les dépenses supprimées, de la plus récemment jetée à la plus ancienne. */
    @Query("SELECT * FROM depenses WHERE projetId = :projetId AND corbeilleLe IS NOT NULL ORDER BY corbeilleLe DESC")
    fun corbeille(projetId: Long): Flow<List<Depense>>

    @Query("SELECT * FROM depenses WHERE projetId = :projetId AND corbeilleLe IS NOT NULL ORDER BY corbeilleLe DESC")
    suspend fun corbeilleSync(projetId: Long): List<Depense>

    @Query("SELECT COUNT(*) FROM depenses WHERE projetId = :projetId AND corbeilleLe IS NOT NULL")
    fun nombreCorbeille(projetId: Long): Flow<Int>

    /** Supprimer = jeter à la corbeille : la pièce jointe reste sur le téléphone. */
    @Query("UPDATE depenses SET corbeilleLe = :horodatage WHERE id = :id")
    suspend fun mettreACorbeille(id: Long, horodatage: Long)

    @Query("UPDATE depenses SET corbeilleLe = NULL WHERE id = :id")
    suspend fun retirerDeCorbeille(id: Long)

    @Insert
    suspend fun ajouterDepense(depense: Depense): Long

    @Update
    suspend fun majDepense(depense: Depense)

    @Query("SELECT * FROM depenses WHERE id = :id")
    suspend fun depense(id: Long): Depense?

    /**
     * Efface la ville de toutes les dépenses (paramétrage) : la donnée de
     * localisation ne reste pas sur le téléphone. Les montants, dates et
     * justificatifs ne bougent pas. Rend le nombre de dépenses touchées.
     */
    @Query("UPDATE depenses SET ville = '' WHERE ville <> ''")
    suspend fun effacerVilles(): Int

    @Query("DELETE FROM depenses WHERE id = :id")
    suspend fun supprimerDepense(id: Long)

    @Query("DELETE FROM depenses WHERE projetId = :id")
    suspend fun supprimerDepensesDe(id: Long)

    @Query("SELECT COUNT(*) FROM depenses WHERE fichier = :fichier")
    suspend fun compterFichier(fichier: String): Int

    /**
     * Combien de dépenses utilisent encore ce fichier (pièce principale ou
     * annexe), corbeille comprise : un fichier partagé ne doit pas être effacé
     * sous les pieds d'une autre dépense.
     */
    @Query(
        "SELECT COUNT(*) FROM depenses WHERE fichier = :fichier " +
            "OR ('|' || fichiersSupplementaires || '|') LIKE ('%|' || :fichier || '|%')",
    )
    suspend fun compterUtilisations(fichier: String): Int

    /** Fills the payment method of the expenses recorded before the feature. */
    @Query("UPDATE depenses SET moyenPaiement = :moyen WHERE moyenPaiement = ''")
    suspend fun remplirMoyenPaiement(moyen: String): Int
}

@Database(entities = [Projet::class, Depense::class, Profil::class], version = 16, exportSchema = false)
abstract class NotesDb : RoomDatabase() {
    abstract fun dao(): NotesDao
    abstract fun profilsDao(): ProfilsDao

    companion object {
        @Volatile
        private var instance: NotesDb? = null

        /**
         * Real migration rather than a destructive one: a new version of the app
         * must never wipe the expenses already recorded. Columns are added with
         * defaults, so earlier rows stay valid.
         */
        /** 14 -> 15 : adresse d'envoi rapide sur les profils. */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profils ADD COLUMN emailMailto TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * 15 -> 16 : ville de la dépense. Vide par défaut, donc les dépenses
         * déjà saisies restent valides et s'affichent comme avant ; aucune
         * donnée de localisation n'est fabriquée pour elles.
         */
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN ville TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN distanceKm INTEGER")
                db.execSQL("ALTER TABLE depenses ADD COLUMN trajet TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN indemniteCentimes INTEGER")
                db.execSQL("ALTER TABLE depenses ADD COLUMN fraisAnnexesCentimes INTEGER")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN refacturable INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE depenses ADD COLUMN fichiersSupplementaires TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE projets ADD COLUMN cloture INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projets ADD COLUMN clotureLe INTEGER")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN moyenPaiement TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN sensTrajet TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN participants TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN societeParticipant TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN motifRepas TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE projets ADD COLUMN profilId INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS profils (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "nom TEXT NOT NULL, " +
                        "siret TEXT NOT NULL DEFAULT '', " +
                        "adresse TEXT NOT NULL DEFAULT '', " +
                        "emailDestinataire TEXT NOT NULL DEFAULT '', " +
                        "creeLe INTEGER NOT NULL)",
                )
            }
        }

        /**
         * Les repas se séparent en « midi seul » et « midi avec invité » : les
         * dépenses déjà saisies deviennent « midi seul », ce qui est le cas le
         * plus fréquent et ne change pas leur montant.
         */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE depenses SET type = 'RESTAURANT_MIDI_SEUL' WHERE type = 'RESTAURANT_MIDI'")
            }
        }

        /** Chaque société peut avoir son propre moyen de paiement par défaut. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profils ADD COLUMN moyenPaiementDefaut TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Chaque société peut ajouter ses propres moyens de paiement. */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profils ADD COLUMN moyensPaiement TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * La corbeille : une dépense supprimée n'est plus listée mais reste en
         * base, avec sa pièce jointe, jusqu'à la suppression définitive.
         * `NULL` = dépense active, donc toutes les lignes existantes le restent.
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN corbeilleLe INTEGER")
            }
        }

        /**
         * L'archivage range un projet hors de l'accueil sans rien supprimer.
         * `NULL` = projet actif, donc toutes les lignes existantes restent
         * visibles après la mise à jour.
         */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projets ADD COLUMN archiveLe INTEGER")
            }
        }

        /**
         * Date du dernier envoi des justificatifs à la comptabilité. `NULL` pour
         * les projets existants : ils seront donc proposés à l'archivage, ce qui
         * est le comportement voulu (on ne sait pas s'ils sont partis).
         */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projets ADD COLUMN justificatifsEnvoyesLe INTEGER")
            }
        }

        /**
         * Gares de départ et d'arrivée d'un trajet en train (aéroport en avion),
         * et date du retour d'un aller-retour. Les dépenses déjà saisies gardent
         * des champs vides : rien à convertir.
         */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN gareDepart TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN gareArrivee TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN dateRetour TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Organisme de formation de la dépense (« FOROM », « CNCC Formation »,
         * ou libre). Texte sur la dépense : vider la liste du paramétrage ne
         * touche pas aux dépenses déjà enregistrées.
         */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN organisme TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Numéro de facture et situation du repas. Le numéro sert de repère
         * anti-doublon fiable ; la situation choisit le plafond d'exonération du
         * repas. Les dépenses déjà saisies prennent le défaut : numéro vide et
         * « grand déplacement », qui ne change rien à leur plafond historique.
         */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE depenses ADD COLUMN numFacture TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE depenses ADD COLUMN situationRepas TEXT NOT NULL DEFAULT 'GRAND_DEPLACEMENT'")
            }
        }

        fun get(context: Context): NotesDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                NotesDb::class.java,
                "notes-de-frais.db",
            ).addMigrations(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
                MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
                MIGRATION_14_15, MIGRATION_15_16,
            ).build().also { instance = it }
        }

        /** Closes the database so a restore can replace the file on disk. */
        @Synchronized
        fun fermer() {
            instance?.close()
            instance = null
        }
    }
}
