package de.tecali.scootercontrol

import android.app.Application

class ScooterApp : Application() {
  lateinit var controller: ScooterController
    private set

  override fun onCreate() {
    super.onCreate()
    controller = ScooterController(this)
  }
}
