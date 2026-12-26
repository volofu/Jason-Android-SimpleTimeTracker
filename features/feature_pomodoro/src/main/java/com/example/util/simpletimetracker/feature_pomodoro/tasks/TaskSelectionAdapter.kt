package com.example.util.simpletimetracker.feature_pomodoro.tasks

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.util.simpletimetracker.feature_pomodoro.databinding.TaskSelectionItemBinding
import com.example.util.simpletimetracker.feature_views.extension.setOnClick

class TaskSelectionAdapter(
    private val onClick: (String) -> Unit,
) : ListAdapter<TaskSelectionState.Item, TaskSelectionAdapter.Holder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(TaskSelectionItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        val item = getItem(position)
        tvTaskItemTitle.text = item.title
        tvTaskItemDetails.text = item.details
        root.setOnClick { onClick(item.taskId) }
    }

    class Holder(val binding: TaskSelectionItemBinding) : RecyclerView.ViewHolder(binding.root)

    private object DiffCallback : DiffUtil.ItemCallback<TaskSelectionState.Item>() {
        override fun areItemsTheSame(
            oldItem: TaskSelectionState.Item,
            newItem: TaskSelectionState.Item,
        ): Boolean = oldItem.taskId == newItem.taskId

        override fun areContentsTheSame(
            oldItem: TaskSelectionState.Item,
            newItem: TaskSelectionState.Item,
        ): Boolean = oldItem == newItem
    }
}
