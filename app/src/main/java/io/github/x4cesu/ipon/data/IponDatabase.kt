package io.github.x4cesu.ipon.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/** A new version always needs a tested migration. Never wipe data on update. */
@Database(
    entities = [
        Wallet::class, Category::class, RepeatingRule::class, Entry::class,
        Bill::class, BillPayment::class, Budget::class, Goal::class,
    ],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class IponDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        fun create(context: Context): IponDatabase =
            Room.databaseBuilder(context, IponDatabase::class.java, "ipon.db").build()
    }
}
