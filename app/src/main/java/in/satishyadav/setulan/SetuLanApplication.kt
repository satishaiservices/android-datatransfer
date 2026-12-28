package `in`.satishyadav.setulan

import android.app.Application
import `in`.satishyadav.setulan.data.session.SessionController

class SetuLanApplication : Application() {
    val sessionController: SessionController by lazy {
        SessionController(this)
    }
}
