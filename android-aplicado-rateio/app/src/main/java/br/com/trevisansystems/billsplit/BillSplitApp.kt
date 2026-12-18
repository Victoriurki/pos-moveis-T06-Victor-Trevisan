package br.com.trevisansystems.billsplit

import android.app.Application
import br.com.trevisansystems.billsplit.di.AppContainer

class BillSplitApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
