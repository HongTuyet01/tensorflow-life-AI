package com.example.ai3;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ViewHolder> {
    private final List<Message> messages = new ArrayList<>();

    public void addMessage(Message m) {
        messages.add(m);
        notifyItemInserted(messages.size()-1);
    }

    public void setMessages(List<Message> list) {
        messages.clear(); if (list != null) messages.addAll(list); notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.chat_message_item, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Message m = messages.get(position);
        holder.tv.setText(m.text);
        // simple styling: user messages prefix
        if (m.isUser) {
            holder.tv.setBackgroundResource(android.R.drawable.dialog_holo_dark_frame);
        } else {
            holder.tv.setBackgroundResource(android.R.drawable.dialog_holo_light_frame);
        }
    }

    @Override
    public int getItemCount() { return messages.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tv;
        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tv = itemView.findViewById(R.id.tvChatMessage);
        }
    }
}

class Message {
    final String text;
    final boolean isUser;
    Message(String t, boolean u) { text = t; isUser = u; }
}

