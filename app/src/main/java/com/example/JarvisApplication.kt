package com.example

import android.app.Application
import com.example.ai.AIResponseParser
import com.example.ai.GeminiClient
import com.example.ai.GeminiRepository
import com.example.ai.GroqClient
import com.example.automation.AppLauncher
import com.example.automation.CommandExecutor
import com.example.automation.DeviceController
import com.example.calls.IncomingCallCoordinator
import com.example.data.JarvisDatabase
import com.example.data.SettingsRepository
import com.example.permissions.PermissionManager
import com.example.security.SecureKeyStorage

class JarvisApplication : Application() {
    lateinit var database: JarvisDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var secureKeyStorage: SecureKeyStorage
        private set
    lateinit var geminiRepository: GeminiRepository
        private set
    lateinit var appLauncher: AppLauncher
        private set
    lateinit var deviceController: DeviceController
        private set
    lateinit var commandExecutor: CommandExecutor
        private set
    lateinit var permissionManager: PermissionManager
        private set
    lateinit var incomingCallCoordinator: IncomingCallCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        database = JarvisDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        secureKeyStorage = SecureKeyStorage(this)
        geminiRepository = GeminiRepository(
            secureKeyStorage = secureKeyStorage,
            geminiClient = GeminiClient(),
            groqClient = GroqClient(),
            parser = AIResponseParser()
        )
        appLauncher = AppLauncher(this)
        deviceController = DeviceController(this)
        commandExecutor = CommandExecutor(
            context = this,
            appLauncher = appLauncher,
            deviceController = deviceController,
            dao = database.conversationDao()
        )
        permissionManager = PermissionManager(this)
        incomingCallCoordinator = IncomingCallCoordinator(
            context = this,
            settingsRepository = settingsRepository
        )
    }
}
