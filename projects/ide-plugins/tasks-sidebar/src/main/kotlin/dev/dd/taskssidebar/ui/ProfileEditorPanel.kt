package dev.dd.taskssidebar.ui

import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TrackerKind
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JTextField

/**
 * Форма создания и правки профиля: выбор сервиса и поля, зависящие от него.
 * Поле токена — пароль; введённое значение в настройки не пишется.
 */
class ProfileEditorPanel(
    private val tester: ConnectionTester = DefaultConnectionTester,
    private val storedToken: () -> String? = { null },
) : JPanel(BorderLayout()) {
    private val name = JTextField()
    private val service = JComboBox<TrackerKind>()
    private val clickUpToken = JPasswordField()
    private val tokenPath = JTextField()
    private val siteUrl = JTextField()
    private val email = JTextField()
    private val jiraToken = JPasswordField()
    private val status = JLabel(" ")
    private val testButton = JButton("Test connection")
    private val serviceCards = JPanel(CardLayout())
    private var profileId: String = ""
    private var workspace: String = ""
    private val clickUpHint = JLabel("Leave the token blank to keep the saved one, or to use the token file.")
    private val jiraHint = JLabel("Leave the token blank to keep the saved one. The token is stored in the IDE password safe.")

    init {
        isOpaque = true
        background = TasksSidebarColors.panel
        border = JBUI.Borders.empty(12)
        service.model = DefaultComboBoxModel(TrackerKind.entries.toTypedArray())
        service.renderer =
            object : javax.swing.DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: javax.swing.JList<*>,
                    value: Any?,
                    index: Int,
                    isSelected: Boolean,
                    cellHasFocus: Boolean,
                ): java.awt.Component {
                    val component = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
                    if (value is TrackerKind) {
                        text = value.label()
                    }
                    return component
                }
            }
        service.addActionListener { showServiceFields() }
        clickUpHint.foreground = TasksSidebarColors.muted
        jiraHint.foreground = TasksSidebarColors.muted
        status.foreground = TasksSidebarColors.muted
        testButton.addActionListener { testConnection() }

        val clickUp = serviceForm()
        addServiceField(clickUp, 0, "API token", clickUpToken)
        addServiceField(clickUp, 1, "Token file path (optional)", tokenPath)
        addHint(clickUp, 2, clickUpHint)
        val jira = serviceForm()
        addServiceField(jira, 0, "Site URL", siteUrl)
        addServiceField(jira, 1, "Email", email)
        addServiceField(jira, 2, "API token", jiraToken)
        addHint(jira, 3, jiraHint)
        serviceCards.isOpaque = false
        serviceCards.add(clickUp, TrackerKind.CLICKUP.name)
        serviceCards.add(jira, TrackerKind.JIRA.name)

        val form = JPanel(GridBagLayout())
        form.isOpaque = false
        addServiceField(form, 0, "Profile name", name)
        addServiceField(form, 1, "Service", service)
        val cardsConstraints = GridBagConstraints()
        cardsConstraints.gridx = 0
        cardsConstraints.gridy = 2
        cardsConstraints.gridwidth = 2
        cardsConstraints.weightx = 1.0
        cardsConstraints.fill = GridBagConstraints.HORIZONTAL
        cardsConstraints.insets = Insets(4, 0, 4, 0)
        form.add(serviceCards, cardsConstraints)
        val testConstraints = GridBagConstraints()
        testConstraints.gridx = 1
        testConstraints.gridy = 3
        testConstraints.anchor = GridBagConstraints.EAST
        testConstraints.insets = Insets(8, 0, 4, 0)
        form.add(testButton, testConstraints)
        val statusConstraints = GridBagConstraints()
        statusConstraints.gridx = 0
        statusConstraints.gridy = 4
        statusConstraints.gridwidth = 2
        statusConstraints.weightx = 1.0
        statusConstraints.fill = GridBagConstraints.HORIZONTAL
        statusConstraints.insets = Insets(4, 0, 0, 0)
        form.add(status, statusConstraints)

        add(form, BorderLayout.NORTH)
        showServiceFields()
    }

    fun load(
        profile: TaskProfile?,
        newId: String = "",
    ) {
        profileId = profile?.id ?: newId
        workspace = profile?.workspace.orEmpty()
        name.text = profile?.name.orEmpty()
        service.selectedItem = profile?.tracker ?: TrackerKind.CLICKUP
        tokenPath.text = profile?.tokenPath.orEmpty()
        siteUrl.text = profile?.siteUrl.orEmpty()
        email.text = profile?.email.orEmpty()
        clickUpToken.text = ""
        jiraToken.text = ""
        status.text = " "
        showServiceFields()
    }

    fun showService(tracker: TrackerKind) {
        service.selectedItem = tracker
        showServiceFields()
    }

    fun selectedService(): TrackerKind = service.selectedItem as? TrackerKind ?: TrackerKind.CLICKUP

    fun draft(): ProfileDraft {
        val tracker = selectedService()
        val typed =
            when (tracker) {
                TrackerKind.CLICKUP -> String(clickUpToken.password)
                TrackerKind.JIRA -> String(jiraToken.password)
            }
        return ProfileDraft(
            id = profileId,
            name = name.text.trim(),
            tracker = tracker,
            workspace = workspace.ifBlank { name.text.trim() },
            tokenPath = tokenPath.text.trim(),
            siteUrl = siteUrl.text.trim(),
            email = email.text.trim(),
            token = typed,
        )
    }

    fun clickUpFieldsVisible(): Boolean = clickUpToken.isShowing && selectedService() == TrackerKind.CLICKUP

    fun jiraFieldsVisible(): Boolean = siteUrl.isShowing && selectedService() == TrackerKind.JIRA

    private fun showServiceFields() {
        val tracker = selectedService()
        (serviceCards.layout as CardLayout).show(serviceCards, tracker.name)
        revalidate()
        repaint()
    }

    private fun testConnection() {
        val result = tester.test(draft(), storedToken())
        status.text = result.message
        status.foreground = if (result.ok) TasksSidebarColors.text else TasksSidebarColors.muted
    }

    private fun serviceForm(): JPanel {
        val panel = JPanel(GridBagLayout())
        panel.isOpaque = false
        return panel
    }

    private fun addServiceField(
        parent: JPanel,
        row: Int,
        title: String,
        field: java.awt.Component,
    ) {
        val labelConstraints = GridBagConstraints()
        labelConstraints.gridx = 0
        labelConstraints.gridy = row
        labelConstraints.anchor = GridBagConstraints.WEST
        labelConstraints.insets = Insets(0, 0, 8, 8)
        val label = JLabel(title)
        label.foreground = TasksSidebarColors.text
        parent.add(label, labelConstraints)
        val fieldConstraints = GridBagConstraints()
        fieldConstraints.gridx = 1
        fieldConstraints.gridy = row
        fieldConstraints.weightx = 1.0
        fieldConstraints.fill = GridBagConstraints.HORIZONTAL
        fieldConstraints.insets = Insets(0, 0, 8, 0)
        parent.add(field, fieldConstraints)
    }

    private fun addHint(
        parent: JPanel,
        row: Int,
        hint: JLabel,
    ) {
        val constraints = GridBagConstraints()
        constraints.gridx = 0
        constraints.gridy = row
        constraints.gridwidth = 2
        constraints.fill = GridBagConstraints.HORIZONTAL
        constraints.insets = Insets(0, 0, 8, 0)
        parent.add(hint, constraints)
    }
}
