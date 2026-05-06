package com.example.realapidemo

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.realapidemo.databinding.ActivityMainBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val vm: LoginViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnLogin.setOnClickListener {
            vm.login(
                binding.etUsername.text?.toString().orEmpty(),
                binding.etPassword.text?.toString().orEmpty()
            )
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { render(it) }
            }
        }
    }

    private fun render(s: LoginState) {
        // Hide the entire login form once we've authenticated, so the
        // dashboard text dominates the screen (and any test screenshot).
        val onLoginScreen = s !is LoginState.Success
        binding.tilUsername.visibility = if (onLoginScreen) View.VISIBLE else View.GONE
        binding.tilPassword.visibility = if (onLoginScreen) View.VISIBLE else View.GONE
        binding.btnLogin.visibility = if (onLoginScreen) View.VISIBLE else View.GONE

        binding.progress.visibility = if (s is LoginState.Loading) View.VISIBLE else View.GONE
        binding.tvDashboard.visibility = if (s is LoginState.Success) View.VISIBLE else View.GONE
        binding.tvError.visibility = if (s is LoginState.Error) View.VISIBLE else View.GONE

        when (s) {
            is LoginState.Success -> {
                binding.tvTitle.text = "Welcome"
                binding.tvDashboard.text =
                    "Welcome ${s.data.firstName ?: s.data.username ?: "user"}"
            }
            is LoginState.Error -> {
                binding.tvError.text = s.message
            }
            else -> Unit
        }
    }
}
