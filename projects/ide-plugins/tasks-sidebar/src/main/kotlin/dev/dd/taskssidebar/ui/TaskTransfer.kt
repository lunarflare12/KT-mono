package dev.dd.taskssidebar.ui

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import javax.swing.JComponent
import javax.swing.TransferHandler

/**
 * Перенос id задачи при перетаскивании карточки. Используется id перетаскиваемой
 * задачи, а не выбранной в панели.
 */
object TaskTransfer {
    val flavor: DataFlavor = DataFlavor(String::class.java, "tasks-sidebar-task-id")

    fun transferable(taskId: String): Transferable =
        object : Transferable {
            override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(flavor, DataFlavor.stringFlavor)

            override fun isDataFlavorSupported(dataFlavor: DataFlavor): Boolean =
                dataFlavor == flavor || dataFlavor == DataFlavor.stringFlavor

            override fun getTransferData(dataFlavor: DataFlavor): Any {
                if (!isDataFlavorSupported(dataFlavor)) {
                    throw UnsupportedFlavorException(dataFlavor)
                }
                return taskId
            }
        }

    fun taskId(support: TransferHandler.TransferSupport): String? =
        runCatching {
            val transferable = support.transferable
            val value =
                when {
                    transferable.isDataFlavorSupported(flavor) -> transferable.getTransferData(flavor)
                    transferable.isDataFlavorSupported(DataFlavor.stringFlavor) ->
                        transferable.getTransferData(DataFlavor.stringFlavor)
                    else -> null
                }
            (value as? String)?.trim()?.ifEmpty { null }
        }.getOrNull()

    fun exportHandler(): TransferHandler =
        object : TransferHandler("text") {
            override fun getSourceActions(component: JComponent): Int = COPY_OR_MOVE

            override fun createTransferable(component: JComponent): Transferable? {
                val id = component.getClientProperty(TASK_ID_KEY) as? String
                return id?.let { transferable(it) }
            }
        }

    const val TASK_ID_KEY = "tasks-sidebar.task-id"
}
